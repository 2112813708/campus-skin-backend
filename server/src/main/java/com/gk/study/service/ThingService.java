package com.gk.study.service;


import com.gk.study.entity.Thing;
import com.gk.study.entity.ThingSku;

import java.util.List;
import java.util.Map;

public interface ThingService {
    List<Thing> getThingList(String keyword, String sort, String c, String tag);
    Map<String, Object> searchThings(String keyword, String sort, String c, String tag, int page, int pageSize);
    List<String> suggestTitles(String keyword, int limit);
    void createThing(Thing thing);
    void deleteThing(String id);

    void updateThing(Thing thing);

    Thing getThingById(String id);

    List<ThingSku> getSkuList(Long thingId);

    void saveSkus(Long thingId, List<ThingSku> skus);

    void addWishCount(String thingId);

    void addCollectCount(String thingId);
}
