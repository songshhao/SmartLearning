package com.smartlearing.smartlearning.modules.tag.controller;

import com.smartlearing.smartlearning.modules.tag.entity.Tag;
import com.smartlearing.smartlearning.modules.tag.service.TagService;
import com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;
/**
 * 文件说明：标签模块控制器，负责该模块的接口入口与请求编排。
 */

@io.swagger.v3.oas.annotations.tags.Tag(name = "标签")
@RestController
@RequestMapping("/api/tag")
public class TagController {
  private final TagService tagService;
  private final ArticleTagMapper articleTagMapper;

  public TagController(TagService tagService, ArticleTagMapper articleTagMapper) {
    this.tagService = tagService;
    this.articleTagMapper = articleTagMapper;
  }

  @Operation(summary = "标签列表")
  @GetMapping("/list")
  // 获取标签列表。
  public List<Tag> list() {
    return tagService.list();
  }

  @Operation(summary = "标签联想（前缀模糊匹配）")
  @GetMapping("/suggest")
  // 根据关键字联想推荐标签。
  public List<Tag> suggest(@org.springframework.web.bind.annotation.RequestParam String q,
      @org.springframework.web.bind.annotation.RequestParam(required = false, defaultValue = "10") Integer limit) {
    String keyword = q == null ? "" : q.trim();
    if (keyword.isEmpty()) {
      return java.util.Collections.emptyList();
    }
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Tag> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.likeRight("name", keyword).last("limit " + (limit == null || limit <= 0 ? 10 : Math.min(50, limit)));
    return tagService.list(qw);
  }

  @Operation(summary = "热门标签（按使用频率排序）")
  @GetMapping("/popular")
  // 获取当前热门标签名称列表。
  public List<String> popular(@RequestParam(required = false, defaultValue = "10") Integer limit) {
    int pageSize = (limit == null || limit <= 0 || limit > 50) ? 10 : limit;

    try {
      // 通过 SQL 查询获取热门标签
      // 这里使用简单的方式：统计 article_tag 表中标签的使用频率
      List<java.util.Map<String, Object>> result = articleTagMapper.selectMaps(
          new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.tag.entity.ArticleTag>()
              .select("tag_id", "COUNT(*) as count")
              .groupBy("tag_id")
              .orderByDesc("count")
              .last("LIMIT " + pageSize));

      // 获取标签ID列表
      List<Long> tagIds = result.stream()
          .map(map -> Long.valueOf(String.valueOf(map.get("tag_id"))))
          .collect(Collectors.toList());

      if (tagIds.isEmpty()) {
        // 如果没有数据，返回一些默认标签
        return List.of("技术", "生活", "学习", "思考", "分享", "编程", "前端", "后端", "设计", "产品");
      }

      // 根据ID获取标签名称，保持排序
      List<Tag> tags = tagService.listByIds(tagIds);
      java.util.Map<Long, String> tagIdToName = tags.stream()
          .collect(Collectors.toMap(Tag::getId, Tag::getName));

      // 按原始排序返回标签名称
      return tagIds.stream()
          .map(tagIdToName::get)
          .filter(name -> name != null)
          .collect(Collectors.toList());

    } catch (Exception e) {
      // 如果查询失败，返回默认标签
      return List.of("技术", "生活", "学习", "思考", "分享", "编程", "前端", "后端", "设计", "产品")
          .stream().limit(pageSize).collect(Collectors.toList());
    }
  }

  @Operation(summary = "创建标签（存在即返回现有）")
  @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
  @org.springframework.web.bind.annotation.PostMapping
  // 创建新标签。
  public java.util.Map<String, Object> create(@org.springframework.web.bind.annotation.RequestParam String name) {
    String n = name == null ? "" : name.trim();
    if (n.isEmpty()) {
      throw new IllegalArgumentException("标签名不能为空");
    }
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Tag> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("name", n);
    Tag existed = tagService.getOne(qw);
    if (existed != null) {
      return java.util.Map.of("id", existed.getId(), "name", existed.getName(), "created", false);
    }
    Tag t = new Tag();
    t.setName(n);
    tagService.save(t);
    return java.util.Map.of("id", t.getId(), "name", t.getName(), "created", true);
  }
}
