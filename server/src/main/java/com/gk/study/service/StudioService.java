package com.gk.study.service;

import com.gk.study.entity.Studio;
import java.util.List;

public interface StudioService {
    List<Studio> getStudioList();
    void createStudio(Studio studio);
    void deleteStudio(String id);
    void updateStudio(Studio studio);
    Studio getStudioById(String id);
}