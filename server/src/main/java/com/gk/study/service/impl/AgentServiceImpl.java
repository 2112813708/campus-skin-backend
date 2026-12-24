package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.entity.AfterSale;
import com.gk.study.entity.Appointment;
import com.gk.study.entity.Order;
import com.gk.study.entity.User;
import com.gk.study.mapper.AfterSaleMapper;
import com.gk.study.service.AgentService;
import com.gk.study.service.AppointmentService;
import com.gk.study.service.OrderService;
import com.gk.study.service.PhysicalAiService;
import com.gk.study.service.UserService;
import com.gk.study.service.WorldModelService;
import com.gk.study.service.EnvStateV2Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AgentServiceImpl implements AgentService {

    private static final int MAX_HISTORY = 12;

    @Autowired
    private UserService userService;

    @Autowired
    private PhysicalAiService physicalAiService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private AppointmentService appointmentService;

    @Autowired
    private AfterSaleMapper afterSaleMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AgentLlmClient llmClient;

    @Autowired
    private WorldModelService worldModelService;

    @Autowired
    private EnvStateV2Service envStateV2Service;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, List<Map<String, String>>> conversations = new ConcurrentHashMap<>();
    private final Map<String, PendingAction> pendingActions = new ConcurrentHashMap<>();

    @Override
    public Map<String, Object> chat(Map<String, Object> body, String userToken, String adminToken) {
        String message = clean(value(body, "message"));
        if (!StringUtils.hasText(message)) {
            throw new IllegalArgumentException("消息不能为空");
        }
        if (message.length() > 2000) {
            throw new IllegalArgumentException("单条消息不能超过 2000 个字符");
        }
        String conversationId = clean(value(body, "conversationId"));
        if (!StringUtils.hasText(conversationId)) {
            conversationId = "conv-" + UUID.randomUUID().toString().replace("-", "");
        }
        String page = clean(value(body, "page"));
        User user = safeUser(userToken);
        User admin = safeAdmin(adminToken);

        LocalResult local = route(message, page, user, admin);
        String source = "local-tool-agent";
        boolean safeForModel = local.tools.stream().allMatch(item -> {
            String name = String.valueOf(item.get("name"));
            return "knowledge.skin".equals(name) || "agent.capabilities".equals(name);
        });
        if (!local.mutating && local.allowModel && safeForModel && llmClient.isConfigured()) {
            String systemPrompt = "你是校园健康护肤平台的统一 AI Agent。"
                    + "你只能根据给定的工具结果回答，不能编造订单、预约、设备或环境状态。"
                    + "回答要清楚、简洁，默认不超过 150 个汉字，先给结论，再给必要步骤，不要输出原始 ID、完整数据库记录或未经提供的字段。"
                    + "涉及设备、退款、取消等敏感操作时，必须提示用户确认并说明权限要求。";
            String context = historyContext(conversationId);
            String verifiedFacts = local.reply + "\n已调用工具："
                    + local.tools.stream().map(item -> String.valueOf(item.get("name")))
                    .reduce((left, right) -> left + ", " + right).orElse("无");
            String llmReply = llmClient.complete(systemPrompt,
                    context,
                    "用户问题：" + message + "\n\n已验证事实：\n" + verifiedFacts);
            if (StringUtils.hasText(llmReply)) {
                local.reply = llmReply;
                source = "hybrid-llm-agent";
            }
        }

        appendHistory(conversationId, "user", message);
        appendHistory(conversationId, "assistant", local.reply);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conversationId", conversationId);
        result.put("reply", local.reply);
        result.put("source", source);
        result.put("mode", llmClient.isConfigured() ? "hybrid" : "local");
        result.put("authenticated", user != null || admin != null);
        result.put("tools", local.tools);
        result.put("quickReplies", local.quickReplies);
        if (local.pendingAction != null) {
            result.put("pendingAction", pendingActionView(local.pendingAction));
        }
        return result;
    }

    @Override
    public Map<String, Object> confirmAction(String actionId, String adminToken, String userToken) {
        if (!StringUtils.hasText(actionId)) {
            throw new IllegalArgumentException("待确认动作 ID 不能为空");
        }
        PendingAction action = pendingActions.get(actionId);
        if (action == null) {
            throw new IllegalArgumentException("待确认动作不存在或已处理");
        }
        if (action.expiresAt < System.currentTimeMillis()) {
            pendingActions.remove(actionId);
            throw new IllegalArgumentException("动作确认已超时，请重新发起");
        }
        if ("PENDING".equals(action.status) && action.adminOnly) {
            User admin = safeAdmin(adminToken);
            if (admin == null) {
                throw new IllegalArgumentException("该动作需要管理员登录后确认");
            }
            action.requestedBy = parseLong(admin.getId());
        }
        User user = null;
        if ("PENDING".equals(action.status) && action.userOnly) {
            user = safeUser(userToken);
            if (user == null || !String.valueOf(user.getId()).equals(String.valueOf(action.userId))) {
                throw new IllegalArgumentException("该动作需要对应账号登录后确认");
            }
        }
        if ("DEVICE_ACTION".equals(action.type)) {
            Map<String, Object> execution = physicalAiService.createManualAction(
                    action.commandType, action.reason, action.requestedBy);
            action.status = "CONFIRMED";
            action.result = execution;
            Map<String, Object> result = new LinkedHashMap<>(execution);
            result.put("actionId", action.id);
            result.put("status", "CONFIRMED");
            return result;
        }
        if ("APPOINTMENT_CANCEL".equals(action.type)) {
            Appointment appointment = appointmentService.getAppointmentById(action.resourceId);
            if (appointment == null || !String.valueOf(user.getId()).equals(appointment.getUserId())) {
                throw new IllegalArgumentException("预约不存在或不属于当前账号");
            }
            appointmentService.cancelAppointment(action.resourceId);
            action.status = "CONFIRMED";
            return actionConfirmed("预约已取消");
        }
        if ("ORDER_CANCEL".equals(action.type)) {
            Order order = orderService.getOrderById(parseLong(action.resourceId));
            if (order == null || !String.valueOf(user.getId()).equals(order.getUserId())) {
                throw new IllegalArgumentException("订单不存在或不属于当前账号");
            }
            if (!"1".equals(order.getStatus())) {
                throw new IllegalArgumentException("当前订单状态不允许取消");
            }
            orderService.advanceOrder(order.getId(), "7");
            action.status = "CONFIRMED";
            return actionConfirmed("订单已取消");
        }
        if ("AFTER_SALE_CREATE".equals(action.type)) {
            Order order = orderService.getOrderById(parseLong(action.resourceId));
            if (order == null || !String.valueOf(user.getId()).equals(order.getUserId())) {
                throw new IllegalArgumentException("订单不存在或不属于当前账号");
            }
            if (!"2".equals(order.getStatus()) && !"3".equals(order.getStatus())) {
                throw new IllegalArgumentException("当前订单状态不能申请售后");
            }
            QueryWrapper<AfterSale> activeWrapper = new QueryWrapper<>();
            activeWrapper.eq("order_id", order.getId()).in("status", "PENDING", "APPROVED");
            if (afterSaleMapper.selectCount(activeWrapper) > 0) {
                throw new IllegalArgumentException("该订单已有处理中的售后申请");
            }
            String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            AfterSale afterSale = new AfterSale();
            afterSale.setOrderId(order.getId());
            afterSale.setUserId(parseLong(user.getId()));
            afterSale.setType("REFUND");
            afterSale.setReason("用户通过智能体申请售后");
            afterSale.setDescription(action.reason);
            afterSale.setStatus("PENDING");
            afterSale.setDueTime(LocalDateTime.now().plusHours(24)
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            afterSale.setEscalationLevel(0);
            afterSale.setCreateTime(now);
            afterSale.setUpdateTime(now);
            afterSaleMapper.insert(afterSale);
            orderService.advanceOrder(order.getId(), "8");
            action.status = "CONFIRMED";
            return actionConfirmed("售后申请已提交");
        }
        if ("MEMBER_CHECKIN".equals(action.type)) {
            if (checkedInToday(parseLong(user.getId()))) {
                throw new IllegalArgumentException("今天已经签到");
            }
            String today = new SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
            jdbcTemplate.update(
                    "insert into b_member_checkin (user_id, checkin_date, create_time) values (?, ?, now())",
                    parseLong(user.getId()), today);
            jdbcTemplate.update(
                    "insert into b_points_ledger " +
                            "(user_id, amount, source, source_id, remark, expire_time, create_time) " +
                            "values (?, 5, 'CHECKIN', ?, '每日签到奖励', date_add(now(), interval 365 day), now())",
                    parseLong(user.getId()), today);
            jdbcTemplate.update(
                    "update b_user set score = coalesce(score, '0') + 5, " +
                            "growth_value = coalesce(growth_value, 0) + 5, " +
                            "level_expire_time = date_add(now(), interval 1 year) where id = ?",
                    parseLong(user.getId()));
            action.status = "CONFIRMED";
            Map<String, Object> result = actionConfirmed("签到成功，积分增加 5");
            result.put("reward", 5);
            return result;
        }
        throw new IllegalArgumentException("暂不支持该动作类型");
    }

    @Override
    public Map<String, Object> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("online", true);
        result.put("mode", llmClient.isConfigured() ? "hybrid" : "local");
        result.put("modelConfigured", llmClient.isConfigured());
        result.put("model", llmClient.isConfigured() ? llmClient.modelName() : null);
        result.put("tools", toolNames());
        return result;
    }

    private LocalResult route(String message, String page, User user, User admin) {
        String lower = message.toLowerCase();
        if (containsAny(lower, "订单", "物流", "快递", "发货", "退款", "售后", "退货")
                || (containsAny(lower, "我的", "查一下", "看看") && containsAny(lower, "买了", "买的"))) {
            return orderOrAfterSaleAgent(message, user);
        }
        if (containsAny(lower, "预约", "技师", "医生", "工作室", "到店")) {
            return appointmentAgent(message, user);
        }
        if (containsAny(lower, "会员", "积分", "等级", "签到", "优惠券")) {
            return memberAgent(message, user);
        }
        if (containsAny(lower, "肤质", "皮肤", "检测", "出油", "痘痘", "敏感")) {
            return skinAgent();
        }
        if (containsAny(lower, "环境", "温度", "湿度", "光照", "空气", "设备", "加湿", "通风", "补光")
                || (containsString(page, "environment") && containsAny(lower, "现在", "怎么样", "状态", "控制", "调节"))) {
            return environmentAgent(message, admin);
        }
        if (containsAny(lower, "你是谁", "能做什么", "功能", "怎么用", "帮助", "智能体")) {
            return capabilityAgent();
        }
        if (containsAny(lower, "你好", "您好", "在吗", "hello", "hi")) {
            return result("您好，我是平台统一智能体。我可以查询环境与设备、订单、预约、会员积分和售后进度，"
                    + "管理员登录后还可以提交设备控制动作。");
        }
        LocalResult fallback = result("我暂时没有从问题中识别出具体业务。你可以直接问我："
                + "“现在环境怎么样”“查一下我的订单”“我的预约到哪一步了”或“还差多少积分升级”。");
        fallback.quickReplies = quickReplies("现在环境怎么样", "查一下我的订单", "我的预约", "会员积分");
        return fallback;
    }

    private LocalResult environmentAgent(String message, User admin) {
        LocalResult result = result("");
        result.tools.add(tool("environment.snapshot", "success", "读取最新环境与设备状态"));
        Map<String, Object> overview = physicalAiService.overview();
        Object latestObject = overview.get("latestEnvironment");
        Map<?, ?> latest = asMap(latestObject);
        String temperature = metric(latest.get("temperature"));
        String humidity = metric(latest.get("humidity"));
        String light = String.valueOf(latest.get("light") == null ? "--" : latest.get("light"));
        Object device = overview.get("device");
        boolean online = "ONLINE".equals(asMap(device).get("status"));
        result.toolPayload.put("environment", overview);

        String latestActionType = null;
        List<?> decisionList = asList(overview.get("decisions"));
        if (!decisionList.isEmpty()) {
            Object actionType = asMap(decisionList.get(0)).get("actionType");
            latestActionType = actionType == null ? null : String.valueOf(actionType);
        }
        Map<String, Object> prediction = null;
        try {
            prediction = worldModelService.predict("stm32-01", latestActionType, 30);
            result.tools.add(tool("world_model.predict", "success",
                    "预测未来 30 分钟环境变化，置信度 " + prediction.get("confidence")));
            result.toolPayload.put("worldModelPrediction", prediction);
        } catch (Exception ignored) {
            result.tools.add(tool("world_model.predict", "unavailable", "历史环境样本不足"));
        }
        String v2Recommendation = "";
        try {
            Map<String, Object> plan = envStateV2Service.plan("stm32-01", null);
            result.tools.add(tool("world_model.plan", "success", "完成多动作候选评分"));
            result.toolPayload.put("worldModelPlan", plan);
            Map<?, ?> recommended = asMap(plan.get("recommended"));
            if (recommended.get("action") != null) {
                String action = String.valueOf(recommended.get("action"));
                result.toolPayload.put("recommendedAction", action);
                if (!"OBSERVE".equals(action)) {
                    v2Recommendation = "多动作评分建议：" + actionDisplayName(action)
                            + "，舒适度评分 " + recommended.get("comfortScore") + "。";
                }
            }
        } catch (Exception ignored) {
            result.tools.add(tool("world_model.plan", "unavailable", "env-state-v2 尚未就绪"));
        }

        String command = deviceCommand(message);
        if (command != null) {
            if (admin == null) {
                result.reply = "当前环境为温度 " + temperature + "°C、湿度 " + humidity + "%、光照 "
                        + light + " lux。设备控制属于管理员权限，请先在后台登录，再让我提交动作。";
                result.quickReplies = quickReplies("现在环境怎么样", "查看设备状态", "如何控制设备");
                return result;
            }
            PendingAction action = new PendingAction();
            action.id = "act-" + UUID.randomUUID().toString().replace("-", "");
            action.type = "DEVICE_ACTION";
            action.commandType = command;
            action.title = commandTitle(command);
            action.reason = "智能体收到管理员指令：" + message;
            action.adminOnly = true;
            action.requestedBy = parseLong(admin.getId());
            action.expiresAt = System.currentTimeMillis() + 5 * 60 * 1000L;
            pendingActions.put(action.id, action);
            result.pendingAction = action;
            result.mutating = true;
            result.tools.add(tool("device.propose_action", "pending", action.title + "，等待管理员确认"));
            result.reply = "已生成受控设备方案：" + action.title + "。"
                    + (online ? "设备当前在线。" : "设备当前离线，动作会进入队列，超过有效期将自动失败。")
                    + "请在下方确认后才会真正下发。";
            return result;
        }

        String decisionText = "";
        Object decisions = overview.get("decisions");
        if (!decisionList.isEmpty()) {
            Map<?, ?> decision = asMap(decisionList.get(0));
            Object effect = decision.get("expectedEffect");
            if (effect != null) {
                decisionText = "最近一次建议：" + effect + "。";
            }
        }
        result.reply = "当前温度 " + temperature + "°C、湿度 " + humidity + "%、光照 " + light
                + " lux，设备" + (online ? "在线" : "当前离线") + "。" + decisionText
                + (humidity != null && parseDouble(humidity) < 40 ? "湿度低于建议区间，可考虑加湿。" : "");
        if (prediction != null) {
            Map<?, ?> predicted = asMap(prediction.get("predicted"));
            result.reply += " 世界模型预计 30 分钟后温度 " + predicted.get("temperature")
                    + "°C、湿度 " + predicted.get("humidity") + "%、光照 "
                    + predicted.get("light") + " lux，置信度 "
                    + Math.round(parseDouble(String.valueOf(prediction.get("confidence"))) * 100) + "%。";
        }
        if (StringUtils.hasText(v2Recommendation)) {
            result.reply += " " + v2Recommendation;
        }
        result.quickReplies = admin == null
                ? quickReplies("查看设备状态", "查一下我的订单", "我的预约")
                : quickReplies("开启加湿器", "开启通风", "开启补光灯", "查看当前环境");
        return result;
    }

    private LocalResult orderOrAfterSaleAgent(String message, User user) {
        if (user == null) {
            LocalResult result = result("订单和售后信息属于个人数据，请先登录后我再帮你查询。");
            result.allowModel = false;
            result.quickReplies = quickReplies("如何登录", "现在环境怎么样");
            return result;
        }
        LocalResult result = result("");
        List<Order> orders = orderService.getUserOrderList(user.getId(), null);
        if (orders == null) {
            orders = Collections.emptyList();
        }
        result.tools.add(tool("orders.recent", "success", "读取当前用户最近的订单"));
        result.toolPayload.put("orders", orders.subList(0, Math.min(5, orders.size())));

        if (containsAny(message, "售后", "退款", "退货")) {
            QueryWrapper<AfterSale> wrapper = new QueryWrapper<>();
            wrapper.eq("user_id", parseLong(user.getId())).orderByDesc("create_time").last("limit 5");
            List<AfterSale> afterSales = afterSaleMapper.selectList(wrapper);
            result.tools.add(tool("aftersale.recent", "success", "读取当前用户的售后记录"));
            result.toolPayload.put("afterSales", afterSales);
            if (containsAny(message, "申请", "提交", "办理", "退款", "退货")) {
                Order eligible = orders.stream()
                        .filter(order -> "2".equals(order.getStatus()) || "3".equals(order.getStatus()))
                        .findFirst().orElse(null);
                if (eligible != null) {
                    PendingAction action = userAction(
                            "AFTER_SALE_CREATE",
                            "为订单 " + safeText(eligible.getOrderNumber()) + " 提交售后申请",
                            "智能体根据用户请求生成售后确认单：" + message,
                            user,
                            String.valueOf(eligible.getId()));
                    result.pendingAction = action;
                    result.mutating = true;
                    result.tools.add(tool("aftersale.propose", "pending", "售后申请等待用户确认"));
                    result.reply = "已准备为订单 " + safeText(eligible.getOrderNumber())
                            + " 提交退款售后申请。确认后才会写入售后工单。";
                    result.quickReplies = quickReplies("查一下我的订单", "售后进度");
                    return result;
                }
            }
            if (afterSales.isEmpty()) {
                result.reply = "你没有正在处理的售后记录。已支付或已完成的订单可以在“我的订单”中发起售后，"
                        + "系统会校验订单状态并生成售后工单。";
            } else {
                AfterSale latest = afterSales.get(0);
                result.reply = "你最近一笔售后对应订单 ID " + latest.getOrderId() + "，当前状态为 "
                        + afterSaleStatus(latest.getStatus()) + "，申请原因：" + safeText(latest.getReason()) + "。";
            }
            result.quickReplies = quickReplies("查一下我的订单", "怎么申请售后");
            return result;
        }

        if (containsAny(message, "取消订单")
                || (containsAny(message, "取消", "撤销") && containsAny(message, "订单"))) {
            Order cancellable = orders.stream()
                    .filter(order -> "1".equals(order.getStatus()))
                    .findFirst().orElse(null);
            if (cancellable != null) {
                PendingAction action = userAction(
                        "ORDER_CANCEL",
                        "取消待付款订单 " + safeText(cancellable.getOrderNumber()),
                        "智能体根据用户请求生成订单取消确认单",
                        user,
                        String.valueOf(cancellable.getId()));
                result.pendingAction = action;
                result.mutating = true;
                result.tools.add(tool("orders.cancel", "pending", "订单取消等待用户确认"));
                result.reply = "找到一笔待付款订单：" + safeText(cancellable.getOrderNumber())
                        + "。确认后才会取消。";
                result.quickReplies = quickReplies("查一下我的订单", "怎么申请售后");
                return result;
            }
            result.reply = "当前没有可以取消的待付款订单。";
            result.quickReplies = quickReplies("查一下我的订单", "售后进度");
            return result;
        }

        if (orders.isEmpty()) {
            result.reply = "当前账号还没有订单记录。";
            result.quickReplies = quickReplies("去商城看看", "我的预约");
            return result;
        }
        StringBuilder reply = new StringBuilder("你最近的订单：");
        for (int index = 0; index < Math.min(3, orders.size()); index++) {
            Order order = orders.get(index);
            reply.append("\n").append(index + 1).append(". ")
                    .append(safeText(order.getTitle()))
                    .append("，订单号 ").append(safeText(order.getOrderNumber()))
                    .append("，状态 ").append(orderStatus(order.getStatus()));
            if (order.getTrackingNo() != null) {
                reply.append("，物流 ").append(safeText(order.getLogisticsCompany()))
                        .append(" ").append(order.getTrackingNo());
            }
            reply.append("。");
        }
        result.reply = reply.toString();
        result.quickReplies = quickReplies("怎么申请售后", "我的预约", "会员积分");
        return result;
    }

    private LocalResult appointmentAgent(String message, User user) {
        if (user == null) {
            LocalResult result = result("预约记录需要登录后才能查询。预约入口在顶部“服务预约”，登录后可以选择医生、工作室和时间。");
            result.allowModel = false;
            result.quickReplies = quickReplies("如何登录", "查一下我的订单");
            return result;
        }
        List<Appointment> list = appointmentService.getAppointmentList(user.getId());
        LocalResult result = result("");
        result.tools.add(tool("appointments.recent", "success", "读取当前用户的预约记录"));
        result.toolPayload.put("appointments", list);
        if (list == null || list.isEmpty()) {
            result.reply = "当前没有预约记录。你可以进入“服务预约”，选择医生、空闲工作室和时段提交预约。";
            result.quickReplies = quickReplies("预约怎么操作", "会员积分");
            return result;
        }
        Appointment latest = list.get(0);
        result.reply = "你最近一次预约为 " + safeText(latest.getAppointmentDate()) + " "
                + safeText(latest.getAppointmentTime()) + "，医生 " + safeText(latest.getTechnicianName())
                + "，工作室 " + safeText(latest.getStudioName()) + "，状态 "
                + appointmentStatus(latest.getStatus()) + "。";
        if (containsAny(message, "取消")) {
            if (!"0".equals(latest.getStatus()) && !"1".equals(latest.getStatus())) {
                result.reply += " 该预约当前状态不能取消。";
            } else {
                PendingAction action = userAction(
                        "APPOINTMENT_CANCEL",
                        "取消 " + safeText(latest.getAppointmentDate()) + " "
                                + safeText(latest.getAppointmentTime()) + " 的预约",
                        "智能体根据用户请求生成预约取消确认单",
                        user,
                        latest.getId());
                result.pendingAction = action;
                result.mutating = true;
                result.tools.add(tool("appointments.cancel", "pending", "预约取消等待用户确认"));
                result.reply += " 确认后才会正式取消。";
            }
        }
        result.quickReplies = quickReplies("取消预约", "查一下我的订单", "会员积分");
        return result;
    }

    private LocalResult memberAgent(String message, User user) {
        if (user == null) {
            LocalResult result = result("积分和会员等级需要登录后查询。登录后每天签到可以获得 5 积分。");
            result.allowModel = false;
            result.quickReplies = quickReplies("如何登录", "现在环境怎么样");
            return result;
        }
        LocalResult result = result("");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select score, growth_value as growthValue from b_user where id = ? limit 1",
                parseLong(user.getId()));
        Integer coupons = jdbcTemplate.queryForObject(
                "select count(*) from b_user_coupon where user_id = ? and status = 1",
                Integer.class, parseLong(user.getId()));
        result.tools.add(tool("membership.info", "success", "读取积分、成长值和可用优惠券"));
        result.toolPayload.put("member", rows.isEmpty() ? Collections.emptyMap() : rows.get(0));
        result.toolPayload.put("couponCount", coupons == null ? 0 : coupons);
        Map<String, Object> member = rows.isEmpty() ? Collections.emptyMap() : rows.get(0);
        Object score = member.get("score");
        Object growthValue = member.get("growthValue");
        result.reply = "你当前有 " + (score == null ? 0 : score) + " 积分，成长值 "
                + (growthValue == null ? 0 : growthValue) + "，可用优惠券 " + (coupons == null ? 0 : coupons)
                + " 张。每日签到可获得 5 积分。";
        if (containsAny(message, "签到")) {
            if (checkedInToday(parseLong(user.getId()))) {
                result.reply = "今天已经签到，明天再来即可继续领取积分。";
            } else {
                PendingAction action = userAction(
                        "MEMBER_CHECKIN",
                        "完成今日签到",
                        "每日签到奖励 5 积分",
                        user,
                        null);
                result.pendingAction = action;
                result.mutating = true;
                result.tools.add(tool("membership.checkin", "pending", "签到等待用户确认"));
                result.reply += " 已准备签到，确认后可领取 5 积分。";
            }
        }
        result.quickReplies = quickReplies("今天签到", "查一下我的订单", "我的预约");
        return result;
    }

    private LocalResult skinAgent() {
        LocalResult result = result("AI 肤质检测入口在顶部“肤质检测”。上传自然光下的正脸照片后，"
                + "系统会分析肤质类型、出油、水分、敏感、痘痘等指标，并给出护肤建议与商品推荐。"
                + "检测结果仅作为护肤参考，不替代医学诊断。");
        result.tools.add(tool("knowledge.skin", "success", "读取肤质检测使用说明"));
        result.quickReplies = quickReplies("怎么预约", "皮肤敏感怎么办", "会员积分");
        return result;
    }

    private LocalResult capabilityAgent() {
        LocalResult result = result("我是平台的统一智能体，可以使用受控工具完成这些事："
                + "查询实时环境与设备、为管理员生成设备动作、查询个人订单与物流、查询预约与售后、"
                + "查询会员积分，并回答肤质检测和平台使用问题。"
                + "涉及设备、退款、取消等敏感操作时，我会先给出方案，确认并完成权限校验后再执行。");
        result.tools.add(tool("agent.capabilities", "success", "读取可用工具列表"));
        result.quickReplies = quickReplies("现在环境怎么样", "查一下我的订单", "我的预约", "会员积分");
        return result;
    }

    private LocalResult result(String reply) {
        LocalResult result = new LocalResult();
        result.reply = reply;
        return result;
    }

    private String deviceCommand(String message) {
        if (!containsAny(message, "开", "启动", "打开", "执行", "控制", "调节")) {
            return null;
        }
        if (containsAny(message, "加湿", "湿度")) {
            return "HUMIDIFIER_ON";
        }
        if (containsAny(message, "通风", "风扇", "温度")) {
            return "FAN_ON";
        }
        if (containsAny(message, "补光", "灯光", "光照", "灯")) {
            return "LIGHT_ON";
        }
        return null;
    }

    private String commandTitle(String command) {
        if ("HUMIDIFIER_ON".equals(command)) {
            return "开启加湿器 10 分钟";
        }
        if ("FAN_ON".equals(command)) {
            return "开启通风 5 分钟";
        }
        return "开启补光灯至 70%";
    }

    private String actionDisplayName(String action) {
        if ("HUMIDIFIER_ON".equals(action)) return "开启加湿器";
        if ("FAN_ON".equals(action)) return "开启通风";
        if ("LIGHT_ON".equals(action)) return "开启补光灯";
        if ("HUMIDIFIER+LIGHT".equals(action)) return "加湿并补光";
        if ("FAN+LIGHT".equals(action)) return "通风并补光";
        return "执行环境调节";
    }

    private PendingAction userAction(String type, String title, String reason,
                                     User user, String resourceId) {
        PendingAction action = new PendingAction();
        action.id = "act-" + UUID.randomUUID().toString().replace("-", "");
        action.type = type;
        action.title = title;
        action.reason = reason;
        action.userOnly = true;
        action.userId = parseLong(user.getId());
        action.resourceId = resourceId;
        action.expiresAt = System.currentTimeMillis() + 5 * 60 * 1000L;
        pendingActions.put(action.id, action);
        return action;
    }

    private Map<String, Object> actionConfirmed(String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accepted", true);
        result.put("status", "CONFIRMED");
        result.put("message", message);
        return result;
    }

    private boolean checkedInToday(Long userId) {
        String today = new SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from b_member_checkin where user_id = ? and checkin_date = ?",
                Integer.class, userId, today);
        return count != null && count > 0;
    }

    private Map<String, Object> pendingActionView(PendingAction action) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", action.id);
        view.put("type", action.type);
        view.put("title", action.title);
        view.put("detail", action.reason);
        view.put("adminOnly", action.adminOnly);
        view.put("userOnly", action.userOnly);
        view.put("scope", action.adminOnly ? "ADMIN" : "USER");
        view.put("expiresAt", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                .format(new Date(action.expiresAt)));
        view.put("status", action.status);
        return view;
    }

    private Map<String, Object> tool(String name, String status, String summary) {
        Map<String, Object> tool = new LinkedHashMap<>();
        tool.put("name", name);
        tool.put("status", status);
        tool.put("summary", summary);
        return tool;
    }

    private List<String> toolNames() {
        List<String> tools = new ArrayList<>();
        tools.add("environment.snapshot");
        tools.add("world_model.predict");
        tools.add("world_model.plan");
        tools.add("device.propose_action");
        tools.add("device.confirm_action");
        tools.add("orders.recent");
        tools.add("orders.cancel");
        tools.add("appointments.recent");
        tools.add("appointments.cancel");
        tools.add("aftersale.recent");
        tools.add("aftersale.propose");
        tools.add("membership.info");
        tools.add("membership.checkin");
        tools.add("knowledge.skin");
        return tools;
    }

    private List<String> quickReplies(String... values) {
        List<String> list = new ArrayList<>();
        Collections.addAll(list, values);
        return list;
    }

    private void appendHistory(String conversationId, String role, String text) {
        List<Map<String, String>> history = conversations.computeIfAbsent(
                conversationId, key -> Collections.synchronizedList(new ArrayList<>()));
        Map<String, String> item = new LinkedHashMap<>();
        item.put("role", role);
        item.put("text", limit(text, 1200));
        history.add(item);
        while (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
    }

    private String historyContext(String conversationId) {
        List<Map<String, String>> history = conversations.get(conversationId);
        if (history == null || history.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        synchronized (history) {
            for (Map<String, String> item : history) {
                builder.append(item.get("role")).append(": ")
                        .append(item.get("text")).append("\n");
            }
        }
        return builder.toString();
    }

    private User safeUser(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        try {
            User user = userService.getUserByToken(token);
            return user != null && String.valueOf(User.NormalUser).equals(user.getRole()) ? user : null;
        } catch (Exception e) {
            return null;
        }
    }

    private User safeAdmin(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        try {
            User user = userService.getUserByToken(token);
            return user != null && String.valueOf(User.AdminUser).equals(user.getRole()) ? user : null;
        } catch (Exception e) {
            return null;
        }
    }

    private boolean containsAny(String text, String... values) {
        String content = text == null ? "" : text.toLowerCase();
        for (String value : values) {
            if (content.contains(value.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    private boolean containsString(String text, String value) {
        return text != null && value != null && text.toLowerCase().contains(value.toLowerCase());
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    @SuppressWarnings("unchecked")
    private Map<?, ?> asMap(Object value) {
        if (value instanceof Map) {
            return (Map<?, ?>) value;
        }
        if (value == null) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.convertValue(value, Map.class);
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    @SuppressWarnings("unchecked")
    private List<?> asList(Object value) {
        if (value instanceof List) {
            return (List<?>) value;
        }
        if (value == null) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.convertValue(value, List.class);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private String value(Map<String, Object> body, String key) {
        return body == null || body.get(key) == null ? null : String.valueOf(body.get(key));
    }

    private String metric(Object value) {
        if (value == null) {
            return "--";
        }
        try {
            return String.format("%.1f", Double.parseDouble(String.valueOf(value)));
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (Exception e) {
            return 0;
        }
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }

    private String safeText(String value) {
        return StringUtils.hasText(value) ? value : "--";
    }

    private String orderStatus(String status) {
        if ("1".equals(status)) return "待付款";
        if ("2".equals(status)) return "待发货";
        if ("3".equals(status)) return "待收货";
        if ("5".equals(status)) return "已完成";
        if ("7".equals(status)) return "已取消";
        if ("8".equals(status)) return "售后中";
        if ("9".equals(status)) return "已退款";
        return "处理中";
    }

    private String appointmentStatus(String status) {
        if ("0".equals(status)) return "待确认";
        if ("1".equals(status)) return "已确认";
        if ("2".equals(status)) return "已完成";
        if ("3".equals(status)) return "已取消";
        return "处理中";
    }

    private String afterSaleStatus(String status) {
        if ("PENDING".equals(status)) return "待处理";
        if ("APPROVED".equals(status)) return "已通过";
        if ("REJECTED".equals(status)) return "已驳回";
        return safeText(status);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private String limit(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private static class LocalResult {
        private String reply;
        private final List<Map<String, Object>> tools = new ArrayList<>();
        private final Map<String, Object> toolPayload = new LinkedHashMap<>();
        private List<String> quickReplies = new ArrayList<>();
        private PendingAction pendingAction;
        private boolean mutating;
        private boolean allowModel = true;
    }

    private static class PendingAction {
        private String id;
        private String type;
        private String commandType;
        private String title;
        private String reason;
        private boolean adminOnly;
        private boolean userOnly;
        private Long userId;
        private String resourceId;
        private Long requestedBy;
        private long expiresAt;
        private String status = "PENDING";
        private Map<String, Object> result;
    }
}
