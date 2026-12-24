package com.gk.study.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gk.study.entity.Comment;
import com.gk.study.mapper.CommentMapper;
import com.gk.study.service.CommentService;
import com.gk.study.utils.SensitiveWordUtils;
import com.gk.study.utils.SentimentUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CommentServiceImpl extends ServiceImpl<CommentMapper, Comment> implements CommentService {

    @Autowired
    CommentMapper mapper;

    @Override
    public List<Comment> getCommentList() {
        List<Comment> list = mapper.getList();
        fillSentiment(list);
        return list;
    }

    @Override
    public void createComment(Comment comment) {
        comment.setContent(SensitiveWordUtils.filter(comment.getContent()));
        comment.setCommentTime(String.valueOf(System.currentTimeMillis()));
        comment.setSentiment(SentimentUtils.analyze(comment.getContent()));
        mapper.insert(comment);
    }

    @Override
    public void deleteComment(String id) {
        mapper.deleteById(id);
    }

    @Override
    public void updateComment(Comment comment) {
        if (comment.getContent() != null) {
            comment.setContent(SensitiveWordUtils.filter(comment.getContent()));
        }
        mapper.updateById(comment);
    }

    @Override
    public Comment getCommentDetail(String id) {
        Comment comment = mapper.selectById(id);
        if (comment != null) {
            comment.setSentiment(SentimentUtils.analyze(comment.getContent()));
        }
        return comment;
    }

    @Override
    public List<Comment> getThingCommentList(String thingId, String order) {
        List<Comment> list = mapper.selectThingCommentList(thingId, order);
        fillSentiment(list);
        return list;
    }

    @Override
    public List<Comment> getUserCommentList(String userId) {
        List<Comment> list = mapper.selectUserCommentList(userId);
        fillSentiment(list);
        return list;
    }

    private void fillSentiment(List<Comment> list) {
        if (list == null) {
            return;
        }
        for (Comment comment : list) {
            comment.setSentiment(SentimentUtils.analyze(comment.getContent()));
        }
    }
}
