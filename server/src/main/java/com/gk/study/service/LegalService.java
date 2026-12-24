package com.gk.study.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class LegalService {

    public static final String VERSION = "2026-10-01";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public Map<String, Object> currentDocuments() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("version", VERSION);
        result.put("privacyPolicy", privacyPolicy());
        result.put("userAgreement", userAgreement());
        return result;
    }

    public void recordConsent(Long userId, String type, String version, String ip, String userAgent) {
        String normalizedType = "PRIVACY".equalsIgnoreCase(type) ? "PRIVACY" : "USER_AGREEMENT";
        String normalizedVersion = version == null || version.trim().isEmpty() ? VERSION : version.trim();
        jdbcTemplate.update(
                "insert ignore into b_user_consent " +
                        "(user_id, agreement_type, version, consented, request_ip, user_agent, create_time) " +
                        "values (?, ?, ?, 1, ?, ?, now())",
                userId, normalizedType, normalizedVersion, ip, userAgent);
    }

    private String privacyPolicy() {
        return "校园美妆隐私政策（版本 " + VERSION + "）\n\n"
                + "一、收集范围\n"
                + "为完成注册、登录、下单、支付、配送和售后，我们会处理账号标识、联系方式、收货地址、订单和支付状态、设备与日志信息。支付卡号、支付密码等敏感支付凭据由微信支付或支付宝直接处理，本系统不保存。\n\n"
                + "二、使用目的\n"
                + "上述信息仅用于身份验证、履约、客服、风险控制、安全审计和依法履行义务。未经单独同意，不将个人信息用于其他目的。\n\n"
                + "三、保存与保护\n"
                + "账号、订单和交易记录按业务及法律要求保存；日志按安全策略滚动保存。系统采用访问控制、密码摘要、验证码限流、传输加密和操作审计等措施降低泄露风险。\n\n"
                + "四、共享与委托处理\n"
                + "仅在支付、短信、邮件、物流等必要履约环节向服务商提供最少必要信息，并要求其按照合同和适用法律处理。\n\n"
                + "五、您的权利\n"
                + "您可以通过个人中心查询和更正资料、管理授权，或联系运营方申请访问、复制、删除账号和撤回同意。法律法规另有保存要求的除外。\n\n"
                + "六、未成年人\n"
                + "未成年人应在监护人同意和指导下使用本服务。若发现未经监护人同意收集了未成年人信息，将依法处理。\n\n"
                + "正式上线前，运营主体应结合备案主体、实际数据字段、第三方 SDK 和保存期限完成法律审核，并公布有效联系方式。";
    }

    private String userAgreement() {
        return "校园美妆用户协议（版本 " + VERSION + "）\n\n"
                + "一、账号使用\n"
                + "用户应提供真实、合法、有效的信息，妥善保管账号和密码，不得出租、出借或用于违法活动。\n\n"
                + "二、交易规则\n"
                + "商品信息、库存、价格、优惠和订单状态以系统记录为准。用户提交订单后应在规定时间内完成支付，超时订单将自动取消并恢复库存。\n\n"
                + "三、支付与退款\n"
                + "支付结果以微信支付、支付宝等支付机构的异步通知和查询结果为准。退款申请需符合订单状态、商品性质和售后规则。\n\n"
                + "四、内容与评价\n"
                + "用户不得发布违法、侵权、虚假或误导性内容。平台可对违规评价、图片和账号采取删除、限制功能等措施。\n\n"
                + "五、服务变更与责任\n"
                + "因维护、网络、不可抗力或第三方服务中断导致的暂不可用，平台将尽合理努力恢复。因用户保管不善造成的损失由用户承担，法律另有规定除外。\n\n"
                + "六、协议更新\n"
                + "协议发生重大变化时，将以页面提示、站内通知等方式告知。继续使用前可重新确认。\n\n"
                + "本页面为系统内置模板，正式上线前应由运营主体和专业法律人员结合业务实际完成审核。";
    }
}
