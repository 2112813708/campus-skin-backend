package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Thing;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.ThingService;
import com.gk.study.service.UserBehaviorService;
import com.gk.study.service.UserService;
import com.gk.study.utils.FileUploadUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/thing")
public class ThingController {

    private final static Logger logger = LoggerFactory.getLogger(ThingController.class);

    @Autowired
    ThingService service;

    @Autowired
    UserBehaviorService userBehaviorService;

    @Autowired
    UserService userService;

    @Value("${File.uploadPath}")
    private String uploadPath;

    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(String keyword, String sort, String c, String tag){
        List<Thing> list =  service.getThingList(keyword, sort, c, tag);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @RequestMapping(value = "/search", method = RequestMethod.GET)
    public APIResponse search(String keyword, String sort, String c, String tag,
                              Integer page, Integer pageSize, String anonymousId,
                              HttpServletRequest request) {
        int currentPage = page == null || page < 1 ? 1 : page;
        int size = pageSize == null || pageSize < 1 ? 12 : Math.min(pageSize, 60);
        userBehaviorService.record(resolveUserId(request), anonymousId, "search", null,
                "SEARCH", "WEB", "keyword=" + (keyword == null ? "" : keyword)
                        + ",category=" + (c == null ? "" : c));
        return new APIResponse(
                ResponeCode.SUCCESS,
                "查询成功",
                service.searchThings(keyword, sort, c, tag, currentPage, size)
        );
    }

    @RequestMapping(value = "/suggest", method = RequestMethod.GET)
    public APIResponse suggest(String keyword, Integer limit) {
        int suggestLimit = limit == null || limit < 1 ? 8 : Math.min(limit, 20);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", service.suggestTitles(keyword, suggestLimit));
    }

    @RequestMapping(value = "/detail", method = RequestMethod.GET)
    public APIResponse detail(String id, String anonymousId, HttpServletRequest request){
        Thing thing =  service.getThingById(id);
        Long thingId = null;
        try {
            thingId = Long.parseLong(id);
        } catch (Exception ignored) {
        }
        userBehaviorService.record(resolveUserId(request), anonymousId, "view", thingId,
                "THING_DETAIL", "WEB", thing == null ? null : thing.getTitle());
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", thing);
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Thing thing) throws IOException {
        String url = saveThing(thing);
        if(!StringUtils.isEmpty(url)) {
            thing.cover = url;
        }
        service.createThing(thing);
        Map<String, Object> result = new HashMap<>();
        result.put("id", thing.getId());
        return new APIResponse(ResponeCode.SUCCESS, "创建成功", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public APIResponse delete(@RequestParam("ids") String ids){
        if (ids == null || ids.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "请选择要删除的商品");
        }
        System.out.println("ids===" + ids);
        String[] arr = ids.split(",");
        for (String id : arr) {
            if (!id.trim().isEmpty()) {
                service.deleteThing(id.trim());
            }
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Thing thing) throws IOException {
        String url = saveThing(thing);
        if(!StringUtils.isEmpty(url)) {
            thing.cover = url;
        }
        service.updateThing(thing);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/sku/list", method = RequestMethod.GET)
    public APIResponse skuList(Long thingId) {
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", service.getSkuList(thingId));
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/sku/save", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public APIResponse saveSkus(@RequestParam("thingId") Long thingId,
                                @RequestBody List<com.gk.study.entity.ThingSku> skus) {
        service.saveSkus(thingId, skus);
        return new APIResponse(ResponeCode.SUCCESS, "保存成功");
    }

    public String saveThing(Thing thing) throws IOException {
        String newFileName = FileUploadUtils.saveImage(thing.getImageFile(), uploadPath, "image");
        if(!StringUtils.isEmpty(newFileName)) {
            thing.cover = newFileName;
        }
        return newFileName;
    }

    private Long resolveUserId(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return null;
        }
        try {
            return Long.parseLong(user.getId());
        } catch (Exception e) {
            return null;
        }
    }
}
