package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Comment;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.CommentService;
import com.gk.study.service.UserService;
import com.gk.study.service.UserBehaviorService;
import com.gk.study.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/comment")
public class CommentController {

    private final static Logger logger = LoggerFactory.getLogger(CommentController.class);

    @Autowired
    CommentService service;

    @Autowired
    UserService userService;

    @Autowired
    UserBehaviorService userBehaviorService;

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(){
        List<Comment> list =  service.getCommentList();
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }


    // 商品的所有评论
    @RequestMapping(value = "/listThingComments", method = RequestMethod.GET)
    public APIResponse listThingComments(String thingId, String order){
        List<Comment> list =  service.getThingCommentList(thingId, order);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    // 用户的所有评论
    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/listUserComments", method = RequestMethod.GET)
    public APIResponse listUserComments(String userId, HttpServletRequest request){
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        if (!String.valueOf(User.AdminUser).equals(loginUser.getRole())) {
            userId = loginUser.getId();
        }
        List<Comment> list =  service.getUserCommentList(userId);
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Comment comment, HttpServletRequest request) throws IOException {
        User loginUser = userService.getUserByToken(request.getHeader("TOKEN"));
        if (loginUser == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        if (comment.getContent() == null || comment.getContent().trim().isEmpty()
                || comment.getContent().length() > 500) {
            return new APIResponse(ResponeCode.FAIL, "评论内容不能为空且不能超过500字");
        }
        comment.setUserId(loginUser.getId());
        comment.setLikeCount("0");
        service.createComment(comment);
        userBehaviorService.record(parseLong(loginUser.getId()), null, "comment",
                parseLong(comment.getThingId()), "COMMENT", "WEB", null);
        return new APIResponse(ResponeCode.SUCCESS, "创建成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public APIResponse delete(String ids){
        System.out.println("ids===" + ids);
        // 批量删除
        String[] arr = ids.split(",");
        for (String id : arr) {
            service.deleteComment(id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Comment comment) throws IOException {
        service.updateComment(comment);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/like", method = RequestMethod.POST)
    @Transactional
    public APIResponse like(String id) throws IOException {
        Comment commentBean = service.getCommentDetail(id);
        if (commentBean == null) {
            return new APIResponse(ResponeCode.FAIL, "评论不存在");
        }
        int likeCount = 0;
        try {
            likeCount = Integer.parseInt(commentBean.getLikeCount());
        } catch (Exception ignored) {
        }
        likeCount = likeCount + 1;
        commentBean.setLikeCount(String.valueOf(likeCount));
        service.updateComment(commentBean);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }

}
