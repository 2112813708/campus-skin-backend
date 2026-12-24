package com.gk.study.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.service.AppointmentService;
import com.gk.study.entity.Appointment;
import com.gk.study.entity.Studio;
import com.gk.study.entity.Technician;
import com.gk.study.entity.User;
import com.gk.study.mapper.AppointmentMapper;
import com.gk.study.mapper.StudioMapper;
import com.gk.study.mapper.TechnicianMapper;
import com.gk.study.mapper.UserMapper;
import com.gk.study.mapper.OrderMapper;
import com.gk.study.entity.Order;
import com.gk.study.utils.MemberLevelUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

@Service
public class AppointmentServiceImpl extends ServiceImpl<AppointmentMapper, Appointment> implements AppointmentService {

    @Autowired
    AppointmentMapper mapper;

    @Autowired
    TechnicianMapper technicianMapper;

    @Autowired
    StudioMapper studioMapper;

    @Autowired
    UserMapper userMapper;

    @Autowired
    OrderMapper orderMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private static final List<String> MEMBER_ONLY_SLOTS =
            Arrays.asList("08:00-09:00", "18:00-19:00", "19:00-20:00");

    @Override
    public List<Appointment> getAppointmentList(String userId) {
        QueryWrapper<Appointment> wrapper = new QueryWrapper<>();
        if (userId != null && !userId.isEmpty()) {
            wrapper.eq("user_id", userId);
        }
        // 已取消的预约不再展示，用户端和管理员工单列表都不保留
        wrapper.ne("status", "3");
        wrapper.orderByDesc("create_time");
        List<Appointment> list = mapper.selectList(wrapper);

        for (Appointment app : list) {
            if (app.getTechnicianId() != null) {
                Technician tech = technicianMapper.selectById(app.getTechnicianId());
                if (tech != null) {
                    app.setTechnicianName(tech.getName());
                }
            }
            if (app.getStudioId() != null) {
                Studio studio = studioMapper.selectById(app.getStudioId());
                if (studio != null) {
                    app.setStudioName(studio.getName());
                }
            }
            if (app.getUserId() != null) {
                User user = userMapper.selectById(app.getUserId());
                if (user != null) {
                    app.setUserName(user.getUsername());
                }
            }
        }
        return list;
    }

    @Override
    public void createAppointment(Appointment appointment) {
        Technician technician = technicianMapper.selectById(appointment.getTechnicianId());
        if (technician == null || !"1".equals(technician.getStatus())) {
            throw new RuntimeException("技师不存在或已停用");
        }
        Studio studio = studioMapper.selectById(appointment.getStudioId());
        if (studio == null || !"1".equals(studio.getStatus())) {
            throw new RuntimeException("工作室不存在或当前不可预约");
        }
        if (!isValidSlot(appointment.getAppointmentDate(), appointment.getAppointmentTime())) {
            throw new RuntimeException("请选择有效的预约日期和时间段");
        }
        checkMemberSlotPermission(appointment.getUserId(), appointment.getAppointmentTime());
        checkConflict(
                appointment.getStudioId(),
                appointment.getTechnicianId(),
                appointment.getAppointmentDate(),
                appointment.getAppointmentTime(),
                null);

        appointment.setCreateTime(String.valueOf(System.currentTimeMillis()));
        appointment.setStatus("0");
        mapper.insert(appointment);
    }

    @Override
    public void deleteAppointment(String id) {
        mapper.deleteById(id);
    }

    @Override
    public void updateAppointment(Appointment appointment) {
        if (appointment.getId() == null) {
            throw new RuntimeException("预约ID不能为空");
        }
        Appointment old = mapper.selectById(appointment.getId());
        if (old == null) {
            throw new RuntimeException("预约不存在");
        }
        String newStatus = appointment.getStatus();
        if (!validTransition(old.getStatus(), newStatus)) {
            throw new RuntimeException("当前状态不能执行该操作");
        }

        String studioId = old.getStudioId();
        if ("1".equals(newStatus)) {
            checkConflict(
                    studioId,
                    old.getTechnicianId(),
                    old.getAppointmentDate(),
                    old.getAppointmentTime(),
                    old.getId());
        }

        // 状态流转时不允许修改预约人与时间，避免绕过冲突校验
        appointment.setUserId(old.getUserId());
        appointment.setTechnicianId(old.getTechnicianId());
        appointment.setStudioId(studioId);
        appointment.setAppointmentDate(old.getAppointmentDate());
        appointment.setAppointmentTime(old.getAppointmentTime());
        appointment.setCreateTime(old.getCreateTime());
        mapper.updateById(appointment);
        syncStudioStatus(studioId, newStatus, old.getId());
    }

    @Override
    public Appointment getAppointmentById(String id) {
        return mapper.selectById(id);
    }

    @Override
    public void cancelAppointment(String id) {
        Appointment app = mapper.selectById(id);
        if (app == null) {
            throw new RuntimeException("预约不存在");
        }
        if (!"0".equals(app.getStatus()) && !"1".equals(app.getStatus())) {
            throw new RuntimeException("当前状态不可取消");
        }
        app.setStatus("3");
        mapper.updateById(app);
        syncStudioStatus(app.getStudioId(), "3", app.getId());
    }

    private boolean isValidSlot(String date, String time) {
        if (date == null || time == null || date.trim().isEmpty() || time.trim().isEmpty()) {
            return false;
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            sdf.setLenient(false);
            Date target = sdf.parse(date);
            Date today = sdf.parse(sdf.format(new Date()));
            return !target.before(today);
        } catch (Exception e) {
            return false;
        }
    }

    private void checkConflict(String studioId, String technicianId, String date, String time, String excludeId) {
        QueryWrapper<Appointment> wrapper = new QueryWrapper<>();
        wrapper.in("status", Arrays.asList("0", "1"));
        wrapper.eq("appointment_date", date);
        wrapper.eq("appointment_time", time);
        wrapper.and(w -> w.eq("studio_id", studioId).or().eq("technician_id", technicianId));
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        if (mapper.selectCount(wrapper) > 0) {
            throw new RuntimeException("该时间段已被预约，请选择其他时间");
        }
    }

    private boolean validTransition(String oldStatus, String newStatus) {
        if (oldStatus == null || newStatus == null) {
            return false;
        }
        if ("0".equals(oldStatus)) {
            return "1".equals(newStatus) || "3".equals(newStatus);
        }
        if ("1".equals(oldStatus)) {
            return "2".equals(newStatus) || "3".equals(newStatus);
        }
        return false;
    }

    private void syncStudioStatus(String studioId, String status, String appointmentId) {
        Studio studio = studioMapper.selectById(studioId);
        if (studio == null) {
            return;
        }
        if ("1".equals(status)) {
            studio.setStatus("0");
            studio.setCurrentAppointmentId(appointmentId);
        } else {
            String current = studio.getCurrentAppointmentId();
            if (current == null || current.equals(appointmentId)) {
                studio.setStatus("1");
                studio.setCurrentAppointmentId(null);
            }
        }
        studioMapper.updateById(studio);
    }

    private void checkMemberSlotPermission(String userId, String time) {
        if (!MEMBER_ONLY_SLOTS.contains(time)) {
            return;
        }
        if (userId == null || MemberLevelUtils.levelCodeByPoints(memberPoints(userId)) < 3) {
            throw new RuntimeException("该时段为黄金会员以上专属，请选择其他时段");
        }
    }

    private int memberPoints(String userId) {
        QueryWrapper<Order> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("status", "2");
        List<Order> orders = orderMapper.selectList(wrapper);
        int points = 0;
        for (Order order : orders) {
            try {
                points += (int) Double.parseDouble(order.getPrice() == null ? "0" : order.getPrice());
            } catch (NumberFormatException ignored) {
            }
        }
        Integer checkinCount = jdbcTemplate.queryForObject(
                "select count(*) from b_member_checkin where user_id = ?",
                Integer.class, Long.parseLong(userId));
        return points + (checkinCount == null ? 0 : checkinCount) * 5;
    }
}
