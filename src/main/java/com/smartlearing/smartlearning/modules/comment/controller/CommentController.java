package com.smartlearing.smartlearning.modules.comment.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.dao.ArticleMapper;
import com.smartlearing.smartlearning.modules.comment.param.CommentCreateRequest;
import com.smartlearing.smartlearning.modules.comment.param.CommentVO;
import com.smartlearing.smartlearning.modules.comment.entity.Comment;
import com.smartlearing.smartlearning.modules.comment.entity.CommentLike;
import com.smartlearing.smartlearning.modules.comment.dao.CommentLikeMapper;
import com.smartlearing.smartlearning.modules.comment.dao.CommentMapper;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
/**
 * 文件说明：评论模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "评论")
@RestController
@RequestMapping("/api/comment")
public class CommentController {

  private final CommentMapper commentMapper;
  private final NotificationService notificationService;
  private final CommentLikeMapper commentLikeMapper;
  private final ArticleMapper articleMapper;
  private final UserMapper userMapper;
  private final SystemSettingsRuntimeService systemSettingsRuntimeService;

  public CommentController(CommentMapper commentMapper,
      NotificationService notificationService,
      CommentLikeMapper commentLikeMapper,
      ArticleMapper articleMapper,
      UserMapper userMapper,
      SystemSettingsRuntimeService systemSettingsRuntimeService) {
    this.commentMapper = commentMapper;
    this.notificationService = notificationService;
    this.commentLikeMapper = commentLikeMapper;
    this.articleMapper = articleMapper;
    this.userMapper = userMapper;
    this.systemSettingsRuntimeService = systemSettingsRuntimeService;
  }

  // 从安全上下文中提取当前登录用户 ID，未登录或主体异常时返回空。
  private Long resolveCurrentUserId() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || auth.getPrincipal() == null) {
      return null;
    }

    String principal = String.valueOf(auth.getPrincipal());
    if (principal.isBlank() || "anonymousUser".equalsIgnoreCase(principal)) {
      return null;
    }

    try {
      return Long.parseLong(principal);
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  // 在评论写操作前校验用户身份和封禁状态，避免非法写入。
  private void ensureUserCanWrite(Long userId) {
    if (userId == null || userId <= 0) {
      throw new IllegalArgumentException("Invalid request");
    }

    User current = userMapper.selectById(userId);
    if (current != null && current.getStatus() != null && current.getStatus() == 0) {
      throw new RuntimeException("Your account is banned");
    }
  }

  private void ensureCommentingEnabled() {
    if (!systemSettingsRuntimeService.resolve().allowComment()) {
      throw new IllegalArgumentException("当前站点已关闭评论功能");
    }
  }

  // 查询当前用户是否已经点赞指定评论，用于回填前端交互状态。
  private boolean hasUserLikedComment(Long commentId, Long userId) {
    if (commentId == null || userId == null || userId <= 0) {
      return false;
    }

    QueryWrapper<CommentLike> likeQw = new QueryWrapper<>();
    likeQw.eq("comment_id", commentId).eq("user_id", userId);
    return commentLikeMapper.selectCount(likeQw) > 0;
  }

  // 把空值或异常点赞数收敛为安全整数，避免响应里出现负数。
  private int normalizeLikeCount(Integer count) {
    return count == null ? 0 : Math.max(0, count);
  }

  @Operation(summary = "创建评论")
  @PreAuthorize("isAuthenticated()")
  @PostMapping
  // 创建评论或回复，并在成功后按场景触发文章作者或被回复者通知。
  public Map<String, Object> create(@RequestBody CommentCreateRequest req) {
    Long userId = resolveCurrentUserId();
    ensureUserCanWrite(userId);
    ensureCommentingEnabled();

    Comment c = new Comment();
    c.setArticleId(req.getArticleId());
    c.setParentId(req.getParentId());
    c.setReplyToUserId(req.getReplyToUserId());
    c.setContent(req.getContent());
    c.setUserId(userId);
    c.setLikeCount(0);
    commentMapper.insert(c);

    if (c.getReplyToUserId() != null) {
      notificationService.notifyReply(c.getUserId(), c.getReplyToUserId(), c.getArticleId(), c.getId(), c.getContent());
    } else {
      Article article = articleMapper.selectById(c.getArticleId());
      if (article != null && article.getUserId() != null) {
        notificationService.notifyArticleComment(c.getUserId(), article.getUserId(), c.getArticleId(), c.getId(), c.getContent());
      }
    }

    Map<String, Object> resp = new HashMap<>();
    resp.put("id", c.getId());
    return resp;
  }

  @Operation(summary = "评论列表")
  @GetMapping("/list")
  // 按文章和父评论分页查询评论，同时补齐点赞状态、作者信息与回复结构。
  public IPage<CommentVO> list(@RequestParam Long articleId,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size,
      @RequestParam(required = false) Long parentId) {

    QueryWrapper<Comment> qw = new QueryWrapper<>();
    qw.eq("article_id", articleId);
    if (parentId != null) {
      qw.eq("parent_id", parentId);
    } else {
      qw.and(wrapper -> wrapper.eq("parent_id", 0L).or().isNull("parent_id"));
    }

    IPage<Comment> commentPage = commentMapper.selectPage(new Page<>(page, size), qw);
    IPage<CommentVO> voPage = new Page<>(commentPage.getCurrent(), commentPage.getSize(), commentPage.getTotal());

    Long currentUserId = resolveCurrentUserId();
    List<CommentVO> voRecords = new ArrayList<>();

    for (Comment c : commentPage.getRecords()) {
      CommentVO vo = new CommentVO(c);
      vo.setIsLiked(hasUserLikedComment(c.getId(), currentUserId));

      if (c.getUserId() != null && c.getUserId() > 0) {
        User u = userMapper.selectById(c.getUserId());
        if (u != null) {
          vo.setAuthorName(u.getNickname() != null ? u.getNickname() : u.getUsername());
          vo.setAuthorAvatar(u.getAvatar());
        }
      }

      if (parentId == null || parentId == 0L) {
        QueryWrapper<Comment> childQw = new QueryWrapper<>();
        childQw.eq("article_id", articleId).eq("parent_id", c.getId());
        List<Comment> children = commentMapper.selectList(childQw);

        List<CommentVO> replies = new ArrayList<>();
        for (Comment child : children) {
          CommentVO childVo = new CommentVO(child);
          childVo.setIsLiked(hasUserLikedComment(child.getId(), currentUserId));

          if (child.getUserId() != null && child.getUserId() > 0) {
            User cu = userMapper.selectById(child.getUserId());
            if (cu != null) {
              childVo.setAuthorName(cu.getNickname() != null ? cu.getNickname() : cu.getUsername());
              childVo.setAuthorAvatar(cu.getAvatar());
            }
          }

          if (child.getReplyToUserId() != null && child.getReplyToUserId() > 0) {
            User ru = userMapper.selectById(child.getReplyToUserId());
            if (ru != null) {
              childVo.setReplyToUserName(ru.getNickname() != null ? ru.getNickname() : ru.getUsername());
            }
          }

          replies.add(childVo);
        }
        vo.setReplies(replies);
      }

      voRecords.add(vo);
    }

    voPage.setRecords(voRecords);
    return voPage;
  }

  @Operation(summary = "切换评论点赞状态")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/like")
  // 对评论执行点赞切换：已点赞则取消，未点赞则新增，并同步刷新计数。
  public Map<String, Object> toggleLike(@PathVariable Long id) {
    Long userId = resolveCurrentUserId();
    ensureUserCanWrite(userId);

    Map<String, Object> result = new HashMap<>();
    Comment c = commentMapper.selectById(id);
    if (c == null) {
      result.put("isLiked", false);
      result.put("likeCount", 0);
      return result;
    }

    QueryWrapper<CommentLike> qw = new QueryWrapper<>();
    qw.eq("comment_id", id).eq("user_id", userId);
    CommentLike existed = commentLikeMapper.selectOne(qw);

    boolean isLiked;
    if (existed == null) {
      CommentLike x = new CommentLike();
      x.setCommentId(id);
      x.setUserId(userId);
      commentLikeMapper.insert(x);

      c.setLikeCount(normalizeLikeCount(c.getLikeCount()) + 1);
      commentMapper.updateById(c);
      notificationService.notifyCommentLike(userId, c.getUserId(), c.getArticleId(), c.getId(), c.getContent());
      isLiked = true;
    } else {
      int del = commentLikeMapper.delete(qw);
      if (del > 0) {
        c.setLikeCount(Math.max(0, normalizeLikeCount(c.getLikeCount()) - 1));
        commentMapper.updateById(c);
      }
      isLiked = false;
    }

    Comment latest = commentMapper.selectById(id);
    result.put("isLiked", isLiked);
    result.put("likeCount", latest == null ? 0 : normalizeLikeCount(latest.getLikeCount()));
    return result;
  }

  @Operation(summary = "取消评论点赞")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}/like")
  // 显式取消当前用户对评论的点赞，方便前端走幂等撤销逻辑。
  public Map<String, Object> unlike(@PathVariable Long id) {
    Long userId = resolveCurrentUserId();
    ensureUserCanWrite(userId);

    Map<String, Object> result = new HashMap<>();
    Comment c = commentMapper.selectById(id);
    if (c == null) {
      result.put("isLiked", false);
      result.put("likeCount", 0);
      return result;
    }

    QueryWrapper<CommentLike> qw = new QueryWrapper<>();
    qw.eq("comment_id", id).eq("user_id", userId);
    int del = commentLikeMapper.delete(qw);

    if (del > 0) {
      c.setLikeCount(Math.max(0, normalizeLikeCount(c.getLikeCount()) - 1));
      commentMapper.updateById(c);
    }

    Comment latest = commentMapper.selectById(id);
    result.put("isLiked", false);
    result.put("likeCount", latest == null ? 0 : normalizeLikeCount(latest.getLikeCount()));
    return result;
  }

  @Operation(summary = "删除评论")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}")
  // 删除当前用户有权限操作的评论，并处理对应的级联可见性逻辑。
  public boolean delete(@PathVariable Long id) {
    Comment c = commentMapper.selectById(id);
    if (c == null) {
      return true;
    }

    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId();
    ensureUserCanWrite(userId);

    Set<String> roles = new HashSet<>();
    if (auth != null && auth.getAuthorities() != null) {
      auth.getAuthorities().forEach(a -> roles.add(a.getAuthority()));
    }

    boolean isOwner = c.getUserId() != null && c.getUserId().equals(userId);
    Article article = articleMapper.selectById(c.getArticleId());
    boolean isArticleOwner = article != null && article.getUserId() != null && article.getUserId().equals(userId);
    boolean isAdmin = roles.contains("ROLE_ADMIN") || roles.contains("ADMIN");
    if (!isOwner && !isArticleOwner && !isAdmin) {
      throw new IllegalArgumentException("No permission");
    }

    return commentMapper.deleteById(id) > 0;
  }

  @Operation(summary = "置顶评论")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/pin")
  // 将指定一级评论设为文章置顶评论，必要时会先取消原置顶项。
  public boolean pinComment(@PathVariable Long id) {
    Long userId = resolveCurrentUserId();
    ensureUserCanWrite(userId);

    Comment comment = commentMapper.selectById(id);
    if (comment == null) {
      throw new IllegalArgumentException("Invalid request");
    }

    Article article = articleMapper.selectById(comment.getArticleId());
    if (article == null || article.getUserId() == null || !article.getUserId().equals(userId)) {
      throw new IllegalArgumentException("Invalid request");
    }

    QueryWrapper<Comment> unpinQw = new QueryWrapper<>();
    unpinQw.eq("article_id", comment.getArticleId())
        .eq("is_pinned", true)
        .ne("id", id);
    Comment unpinComment = new Comment();
    unpinComment.setIsPinned(false);
    commentMapper.update(unpinComment, unpinQw);

    if (comment.getParentId() != null && comment.getParentId() != 0) {
      comment.setParentId(0L);
    }

    comment.setIsPinned(true);
    commentMapper.updateById(comment);
    return true;
  }

  @Operation(summary = "取消评论置顶")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}/pin")
  // 取消评论置顶状态，恢复文章评论区的普通排序。
  public boolean unpinComment(@PathVariable Long id) {
    Long userId = resolveCurrentUserId();
    ensureUserCanWrite(userId);

    Comment comment = commentMapper.selectById(id);
    if (comment == null) {
      throw new IllegalArgumentException("Invalid request");
    }

    Article article = articleMapper.selectById(comment.getArticleId());
    if (article == null || article.getUserId() == null || !article.getUserId().equals(userId)) {
      throw new IllegalArgumentException("Invalid request");
    }

    comment.setIsPinned(false);
    commentMapper.updateById(comment);
    return true;
  }
}




