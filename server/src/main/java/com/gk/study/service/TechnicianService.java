package com.gk.study.service;

import com.gk.study.entity.Technician;
import java.util.List;

public interface TechnicianService {
    List<Technician> getTechnicianList();
    void createTechnician(Technician technician);
    void deleteTechnician(String id);
    void updateTechnician(Technician technician);
    Technician getTechnicianById(String id);
}