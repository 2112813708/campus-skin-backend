package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.SkinReport;
import com.gk.study.entity.Thing;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.SkinService;
import com.gk.study.service.ThingService;
import com.gk.study.service.RecommendationService;
import com.gk.study.service.UserBehaviorService;
import com.gk.study.service.UserService;
import com.gk.study.utils.FileUploadUtils;
import com.gk.study.utils.SkinAdvisor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI 肤质检测接口。
 * 图片会转发给本地 ai-service（OpenCV/MediaPipe）分析，结果入库并返回商品推荐。
 */
@RestController
@RequestMapping("/skin")
public class SkinController {

    private static final Logger log = LoggerFactory.getLogger(SkinController.class);

    @Autowired
    private SkinService skinService;

    @Autowired
    private UserService userService;

    @Autowired
    private ThingService thingService;

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private UserBehaviorService userBehaviorService;

    @Value("${File.uploadPath}")
    private String uploadPath;

    @Value("${skin.ai.url:http://127.0.0.1:5001}")
    private String aiUrl;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/analyze")
    @Transactional
    public APIResponse analyze(@RequestParam("file") MultipartFile file, HttpServletRequest request) {
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        if (file == null || file.isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "请先上传人脸图片");
        }

        String imageName;
        byte[] imageBytes;
        try {
            // 必须先读取字节再 transferTo，transferTo 后 MultipartFile 临时文件会被移动
            imageBytes = file.getBytes();
            imageName = FileUploadUtils.saveImage(file, uploadPath, "skin");
        } catch (IOException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }

        Map<String, Object> aiResult = callAiService(imageBytes);
        if (aiResult == null) {
            return new APIResponse(ResponeCode.FAIL, "AI肤质服务未启动，请先运行 ai-service");
        }
        if (!Boolean.TRUE.equals(aiResult.get("face_detected"))) {
            return new APIResponse(ResponeCode.FAIL, "未检测到清晰人脸，请正对光线重新拍摄");
        }

        SkinReport report = new SkinReport();
        report.setUserId(Long.parseLong(loginUser.getId()));
        report.setImage(imageName);
        report.setSkinType(String.valueOf(aiResult.getOrDefault("skin_type", "未知")));
        report.setSkinScore(intValue(aiResult.get("skin_score")));
        report.setOilScore(intValue(aiResult.get("oil_score")));
        report.setMoistureScore(intValue(aiResult.get("moisture_score")));
        report.setSensitivityScore(intValue(aiResult.get("sensitivity_score")));
        report.setAcneScore(intValue(aiResult.get("acne_score")));
        report.setRednessScore(intValue(aiResult.get("redness_score")));
        report.setPoresScore(intValue(aiResult.get("pores_score")));
        report.setDarkCircleScore(intValue(aiResult.get("dark_circle_score")));
        report.setDetector(String.valueOf(aiResult.getOrDefault("detector", "unknown")));
        report.setScoreVersion(String.valueOf(aiResult.getOrDefault("score_version", "heuristic-v1")));
        Map<String, Object> quality = mapValue(aiResult.get("image_quality"));
        report.setQualityScore(intValue(quality.get("quality_score")));
        report.setQualityWarnings(stringList(aiResult.get("quality_warnings")));
        try {
            report.setQualityJson(objectMapper.writeValueAsString(quality));
        } catch (Exception e) {
            report.setQualityJson(null);
        }

        report.setAdvice(SkinAdvisor.advice(report));
        report.setRoutine(SkinAdvisor.routine(report));
        report.setCreateTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        skinService.save(report);

        Map<String, Object> result = new HashMap<>();
        result.put("report", report);
        Map<String, Object> recommendation = recommendationService.recommendForSkin(
                Long.parseLong(loginUser.getId()), report, 6);
        @SuppressWarnings("unchecked")
        List<Thing> recommendedItems = (List<Thing>) recommendation.get("items");
        result.put("recommendations", recommendedItems);
        result.put("recommendationMeta", recommendation);
        userBehaviorService.record(Long.parseLong(loginUser.getId()), null, "skin_analyze",
                null, "SKIN_REPORT", "AI_SERVICE", "reportId=" + report.getId());
        return new APIResponse(ResponeCode.SUCCESS, "检测成功", result);
    }

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/reports")
    public APIResponse reports(HttpServletRequest request) {
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        QueryWrapper<SkinReport> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", Long.parseLong(loginUser.getId()));
        wrapper.orderByDesc("id");
        List<SkinReport> reports = skinService.list(wrapper);
        for (SkinReport report : reports) {
            enrichReport(report);
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", reports);
    }

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/detail")
    public APIResponse detail(Long id, HttpServletRequest request) {
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null || id == null) {
            return new APIResponse(ResponeCode.FAIL, "参数错误");
        }
        SkinReport report = skinService.getById(id);
        if (report == null || !report.getUserId().equals(Long.parseLong(loginUser.getId()))) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        enrichReport(report);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", report);
    }

    private void enrichReport(SkinReport report) {
        report.setAdvice(SkinAdvisor.advice(report));
        report.setRoutine(SkinAdvisor.routine(report));
        if (report.getQualityJson() != null && !report.getQualityJson().trim().isEmpty()) {
            try {
                Map<String, Object> quality = objectMapper.readValue(report.getQualityJson(), Map.class);
                report.setQualityWarnings(stringList(quality.get("warnings")));
            } catch (Exception ignored) {
            }
        }
    }

    private Map<String, Object> callAiService(byte[] bytes) {
        try {
            URL url = new URL(aiUrl + "/skin/analyze");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("Content-Type", "application/octet-stream");

            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            if (code != 200) {
                log.warn("AI service response code: {}", code);
                return null;
            }
            try (InputStream is = conn.getInputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                return objectMapper.readValue(sb.toString(), Map.class);
            }
        } catch (Exception e) {
            log.warn("调用AI肤质服务失败: {} {}", e.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }

    private Integer intValue(Object value) {
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> mapValue(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new HashMap<>();
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List)) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        for (Object item : (List<Object>) value) {
            if (item != null) {
                result.add(String.valueOf(item));
            }
        }
        return result;
    }

    private List<Thing> recommendThings(SkinReport report) {
        List<Thing> all = thingService.getThingList(null, "hot", null, null);
        List<String> keywords = new ArrayList<>();
        String skinType = report.getSkinType() == null ? "" : report.getSkinType();
        if (skinType.contains("油")) {
            keywords.addAll(Arrays.asList("控油", "清爽", "定妆", "粉底"));
        }
        if (skinType.contains("干")) {
            keywords.addAll(Arrays.asList("补水", "保湿", "滋润", "精华", "面霜"));
        }
        if (skinType.contains("敏感") || skinType.contains("混合")) {
            keywords.addAll(Arrays.asList("温和", "舒缓", "修护", "敏感"));
        }
        if (report.getAcneScore() != null && report.getAcneScore() >= 45) {
            keywords.addAll(Arrays.asList("祛痘", "痘", "清洁"));
        }
        if (report.getRednessScore() != null && report.getRednessScore() >= 45) {
            keywords.addAll(Arrays.asList("舒缓", "修护", "敏感"));
        }
        if (report.getDarkCircleScore() != null && report.getDarkCircleScore() >= 45) {
            keywords.addAll(Arrays.asList("眼", "眼霜"));
        }

        List<Thing> matched = all.stream()
                .filter(t -> {
                    String text = (t.getTitle() == null ? "" : t.getTitle())
                            + (t.getDescription() == null ? "" : t.getDescription());
                    return keywords.stream().anyMatch(text::contains);
                })
                .sorted(Comparator.comparing(Thing::getPv, Comparator.nullsFirst(Comparator.reverseOrder())))
                .limit(6)
                .collect(Collectors.toList());
        if (matched.size() < 6) {
            List<Long> ids = matched.stream().map(Thing::getId).collect(Collectors.toList());
            List<Thing> extra = all.stream()
                    .filter(t -> !ids.contains(t.getId()))
                    .sorted(Comparator.comparing(Thing::getPv, Comparator.nullsFirst(Comparator.reverseOrder())))
                    .limit(6 - matched.size())
                    .collect(Collectors.toList());
            matched.addAll(extra);
        }
        return matched;
    }
}
