package com.gk.study.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.entity.VerificationCode;
import com.gk.study.mapper.VerificationCodeMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@Service
public class VerificationCodeService {

    private static final Logger logger = LoggerFactory.getLogger(VerificationCodeService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private VerificationCodeMapper codeMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${app.verification.from:}")
    private String mailFrom;

    @Value("${app.verification.expose-code:false}")
    private boolean exposeCode;

    @Value("${app.verification.expire-minutes:5}")
    private int expireMinutes;

    @Value("${app.verification.interval-seconds:60}")
    private int intervalSeconds;

    @Value("${app.verification.max-per-hour:8}")
    private int maxPerHour;

    @Value("${app.verification.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.verification.sms-endpoint:}")
    private String smsEndpoint;

    @Value("${app.verification.sms-api-key:}")
    private String smsApiKey;

    @Value("${app.verification.sms-sign-name:校园美妆}")
    private String smsSignName;

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> sendCode(String scene, String channel, String target, String requestIp) {
        String normalizedScene = normalizeScene(scene);
        String normalizedChannel = normalizeChannel(channel);
        String normalizedTarget = normalizeTarget(normalizedChannel, target);
        assertRateLimit(normalizedTarget, requestIp);

        String plainCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        VerificationCode entity = new VerificationCode();
        entity.setScene(normalizedScene);
        entity.setChannel(normalizedChannel);
        entity.setTarget(normalizedTarget);
        entity.setCodeHash(hashCode(normalizedScene, normalizedTarget, plainCode));
        entity.setExpireTime(LocalDateTime.now().plusMinutes(expireMinutes).format(DATE_TIME));
        entity.setUsed(0);
        entity.setAttemptCount(0);
        entity.setRequestIp(requestIp);
        entity.setCreateTime(LocalDateTime.now().format(DATE_TIME));
        codeMapper.insert(entity);

        if ("EMAIL".equals(normalizedChannel)) {
            sendEmail(normalizedTarget, normalizedScene, plainCode);
        } else {
            sendSms(normalizedTarget, normalizedScene, plainCode);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("expireMinutes", expireMinutes);
        result.put("channel", normalizedChannel);
        if (exposeCode) {
            result.put("devCode", plainCode);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void verifyAndConsume(String scene, String channel, String target, String code) {
        String normalizedScene = normalizeScene(scene);
        String normalizedChannel = normalizeChannel(channel);
        String normalizedTarget = normalizeTarget(normalizedChannel, target);
        if (!StringUtils.hasText(code)) {
            throw new IllegalArgumentException("验证码不能为空");
        }
        QueryWrapper<VerificationCode> wrapper = new QueryWrapper<>();
        wrapper.eq("scene", normalizedScene)
                .eq("target", normalizedTarget)
                .eq("used", 0)
                .orderByDesc("create_time")
                .last("limit 1");
        VerificationCode entity = codeMapper.selectOne(wrapper);
        if (entity == null) {
            throw new IllegalArgumentException("验证码不存在，请重新获取");
        }
        try {
            if (LocalDateTime.parse(entity.getExpireTime(), DATE_TIME).isBefore(LocalDateTime.now())) {
                entity.setUsed(1);
                codeMapper.updateById(entity);
                throw new IllegalArgumentException("验证码已过期，请重新获取");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("验证码状态异常，请重新获取");
        }
        int attempts = entity.getAttemptCount() == null ? 0 : entity.getAttemptCount();
        if (attempts >= maxAttempts) {
            entity.setUsed(1);
            codeMapper.updateById(entity);
            throw new IllegalArgumentException("验证码尝试次数过多，请重新获取");
        }
        if (!constantTimeEquals(entity.getCodeHash(), hashCode(normalizedScene, normalizedTarget, code.trim()))) {
            entity.setAttemptCount(attempts + 1);
            if (entity.getAttemptCount() >= maxAttempts) {
                entity.setUsed(1);
            }
            codeMapper.updateById(entity);
            throw new IllegalArgumentException("验证码错误");
        }
        entity.setUsed(1);
        codeMapper.updateById(entity);
    }

    private void assertRateLimit(String target, String requestIp) {
        Integer hourly = jdbcTemplate.queryForObject(
                "select count(*) from b_verification_code where request_ip = ? and create_time >= date_sub(now(), interval 1 hour)",
                Integer.class, requestIp == null ? "" : requestIp);
        if (hourly != null && hourly >= maxPerHour) {
            throw new IllegalArgumentException("验证码发送过于频繁，请稍后再试");
        }
        Integer recent = jdbcTemplate.queryForObject(
                "select count(*) from b_verification_code where target = ? and timestampdiff(second, create_time, now()) < ?",
                Integer.class, target, intervalSeconds);
        if (recent != null && recent > 0) {
            throw new IllegalArgumentException("验证码发送过于频繁，请稍后再试");
        }
    }

    private void sendEmail(String target, String scene, String code) {
        if (!StringUtils.hasText(mailHost) || mailSender == null) {
            if (!exposeCode) {
                throw new IllegalStateException("邮箱服务未配置");
            }
            logger.warn("SMTP 未配置，开发验证码 scene={}, target={}, code={}", scene, target, code);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        String from = StringUtils.hasText(mailFrom) ? mailFrom : mailUsername;
        if (!StringUtils.hasText(from)) {
            throw new IllegalStateException("邮箱发件人未配置");
        }
        message.setFrom(from);
        message.setTo(target);
        message.setSubject("校园美妆验证码");
        message.setText("您的验证码是：" + code + "，" + expireMinutes + " 分钟内有效。请勿泄露给他人。");
        mailSender.send(message);
    }

    private void sendSms(String target, String scene, String code) {
        if (!StringUtils.hasText(smsEndpoint)) {
            if (!exposeCode) {
                throw new IllegalStateException("短信服务未配置");
            }
            logger.warn("短信服务未配置，开发验证码 scene={}, target={}, code={}", scene, target, code);
            return;
        }
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("target", target);
            body.put("code", code);
            body.put("scene", scene);
            body.put("signName", smsSignName);
            body.put("expireMinutes", expireMinutes);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (StringUtils.hasText(smsApiKey)) {
                headers.set("X-Api-Key", smsApiKey);
            }
            HttpEntity<String> request = new HttpEntity<>(objectMapper.writeValueAsString(body), headers);
            new RestTemplate().postForEntity(smsEndpoint, request, String.class);
        } catch (Exception e) {
            throw new IllegalStateException("短信发送失败，请稍后重试", e);
        }
    }

    private String normalizeScene(String scene) {
        String value = scene == null ? "" : scene.trim().toUpperCase();
        if (!"REGISTER".equals(value) && !"RESET_PASSWORD".equals(value) && !"BIND_CONTACT".equals(value)) {
            throw new IllegalArgumentException("验证码场景不正确");
        }
        return value;
    }

    private String normalizeChannel(String channel) {
        String value = channel == null ? "EMAIL" : channel.trim().toUpperCase();
        if (!"EMAIL".equals(value) && !"SMS".equals(value)) {
            throw new IllegalArgumentException("验证码渠道仅支持 EMAIL 或 SMS");
        }
        return value;
    }

    private String normalizeTarget(String channel, String target) {
        String value = target == null ? "" : target.trim().toLowerCase();
        if ("EMAIL".equals(channel)) {
            if (!value.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
                throw new IllegalArgumentException("邮箱格式不正确");
            }
        } else if (!value.matches("^1[3-9]\\d{9}$")) {
            throw new IllegalArgumentException("手机号格式不正确");
        }
        return value;
    }

    private String hashCode(String scene, String target, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((scene + ":" + target + ":" + code).getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte b : bytes) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("验证码摘要生成失败", e);
        }
    }

    private boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null || left.length() != right.length()) {
            return false;
        }
        int result = 0;
        for (int i = 0; i < left.length(); i++) {
            result |= left.charAt(i) ^ right.charAt(i);
        }
        return result == 0;
    }
}
