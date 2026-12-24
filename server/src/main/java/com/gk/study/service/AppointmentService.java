package com.gk.study.service;

import com.gk.study.entity.Appointment;
import java.util.List;

public interface AppointmentService {
    List<Appointment> getAppointmentList(String userId);
    void createAppointment(Appointment appointment);
    void deleteAppointment(String id);
    void updateAppointment(Appointment appointment);
    Appointment getAppointmentById(String id);
    void cancelAppointment(String id);
}