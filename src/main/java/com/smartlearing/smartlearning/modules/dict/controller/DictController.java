package com.smartlearing.smartlearning.modules.dict.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.core.io.ClassPathResource;
/**
 * 文件说明：字典模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "字典：性别/职业/地区（级联选择）")
@RestController
@RequestMapping("/api/dict")
public class DictController {

  @Operation(summary = "性别选项")
  @GetMapping("/gender")
  // 返回可选性别枚举列表。
public List<String> genders() {
    return Arrays.asList("male", "female", "unknown");
  }

  private static final List<String> OCCUPATIONS = Arrays.asList(
      "Student", "Software Engineer", "Product Manager", "Designer",
      "Teacher", "Researcher", "Data Analyst", "Operations", "Marketing");

  @Operation(summary = "职业联想（前缀匹配，不区分大小写）")
  @GetMapping("/occupation/suggest")
  // 根据关键字模糊匹配职业建议列表。
public List<String> occupationSuggest(@RequestParam(required = false, defaultValue = "") String q) {
    String prefix = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
    if (prefix.isEmpty())
      return OCCUPATIONS;
    List<String> out = new ArrayList<>();
    for (String o : OCCUPATIONS) {
      if (o.toLowerCase(Locale.ROOT).startsWith(prefix))
        out.add(o);
    }
    return out;
  }

  // ---- 地区（示例数据，支持级联选择） ----
  private static final List<Map<String, String>> COUNTRIES = List.of(map("CN", "中国"));
  private static final Map<String, List<Map<String, String>>> PROVINCES_BY_COUNTRY = new java.util.HashMap<>();
  private static final Map<String, List<Map<String, String>>> CITIES_BY_PROVINCE = new java.util.HashMap<>();
  private static final Map<String, List<Map<String, String>>> DISTRICTS_BY_CITY = new java.util.HashMap<>();

  // 可选：从资源文件加载的全量数据（若存在则优先使用）
  private static List<Map<String, String>> LOADED_COUNTRIES = null;
  private static Map<String, List<Map<String, String>>> LOADED_PROVINCES_BY_COUNTRY = null;
  private static Map<String, List<Map<String, String>>> LOADED_CITIES_BY_PROVINCE = null;
  private static Map<String, List<Map<String, String>>> LOADED_DISTRICTS_BY_CITY = null;

  // 名称到编码的辅助索引（便于支持按中文名查询）
  private static Map<String, String> PROVINCE_NAME_TO_CODE = new HashMap<>();
  private static Map<String, String> CITY_NAME_TO_CODE = new HashMap<>();
  private static Map<String, String> DISTRICT_NAME_TO_CODE = new HashMap<>();

  @PostConstruct
  // 尝试从静态资源加载省市区字典并建立名称映射。
public void tryLoadRegionsFromResource() {
    try {
      // 1) 优先尝试加载 pca-code.json（省市区树）
      ClassPathResource modood = new ClassPathResource("dict/pca-code.json");
      if (modood.exists()) {
        ObjectMapper om = new ObjectMapper();
        JsonNode arr = om.readTree(modood.getInputStream());
        Map<String, List<Map<String, String>>> provinces = new HashMap<>();
        Map<String, List<Map<String, String>>> cities = new HashMap<>();
        Map<String, List<Map<String, String>>> districts = new HashMap<>();
        List<Map<String, String>> countries = new ArrayList<>();
        countries.add(map("CN", "中国"));
        for (JsonNode prov : arr) {
          String pCode = prov.get("code").asText();
          String pName = prov.get("name").asText();
          provinces.computeIfAbsent("CN", k -> new ArrayList<>()).add(map(pCode, pName));
          PROVINCE_NAME_TO_CODE.put(pName, pCode);
          PROVINCE_NAME_TO_CODE.put(stripSuffix(pName), pCode);
          JsonNode cityChildren = prov.get("children");
          if (cityChildren != null && cityChildren.isArray()) {
            for (JsonNode city : cityChildren) {
              String cCode = city.get("code").asText();
              String cName = city.get("name").asText();
              cities.computeIfAbsent(pCode, k -> new ArrayList<>()).add(map(cCode, cName));
              CITY_NAME_TO_CODE.put(cName, cCode);
              CITY_NAME_TO_CODE.put(stripSuffix(cName), cCode);
              JsonNode areaChildren = city.get("children");
              if (areaChildren != null && areaChildren.isArray()) {
                for (JsonNode area : areaChildren) {
                  String aCode = area.get("code").asText();
                  String aName = area.get("name").asText();
                  districts.computeIfAbsent(cCode, k -> new ArrayList<>()).add(map(aCode, aName));
                  DISTRICT_NAME_TO_CODE.put(aName, aCode);
                  DISTRICT_NAME_TO_CODE.put(stripSuffix(aName), aCode);
                }
              }
            }
          }
        }
        LOADED_COUNTRIES = countries;
        LOADED_PROVINCES_BY_COUNTRY = provinces;
        LOADED_CITIES_BY_PROVINCE = cities;
        LOADED_DISTRICTS_BY_CITY = districts;
      }

      // 2) 如未加载到 pca-code，再尝试四段式 regions.json
      if (LOADED_COUNTRIES == null || LOADED_COUNTRIES.isEmpty()) {
        ClassPathResource cpr = new ClassPathResource("dict/regions.json");
        if (cpr.exists()) {
          ObjectMapper om = new ObjectMapper();
          JsonNode root = om.readTree(cpr.getInputStream());
          LOADED_COUNTRIES = toList(root.get("countries"));
          LOADED_PROVINCES_BY_COUNTRY = toMapList(root.get("provincesByCountry"));
          LOADED_CITIES_BY_PROVINCE = toMapList(root.get("citiesByProvince"));
          LOADED_DISTRICTS_BY_CITY = toMapList(root.get("districtsByCity"));
          // 构建名称到编码索引
          if (LOADED_PROVINCES_BY_COUNTRY != null) {
            List<Map<String, String>> provs = LOADED_PROVINCES_BY_COUNTRY.get("CN");
            if (provs != null) {
              for (Map<String, String> p : provs) {
                String code = p.get("code");
                String name = p.get("name");
                PROVINCE_NAME_TO_CODE.put(name, code);
                PROVINCE_NAME_TO_CODE.put(stripSuffix(name), code);
              }
            }
          }
          if (LOADED_CITIES_BY_PROVINCE != null) {
            for (Map.Entry<String, List<Map<String, String>>> e : LOADED_CITIES_BY_PROVINCE.entrySet()) {
              List<Map<String, String>> cs = e.getValue();
              if (cs != null) {
                for (Map<String, String> c : cs) {
                  String code = c.get("code");
                  String name = c.get("name");
                  CITY_NAME_TO_CODE.put(name, code);
                  CITY_NAME_TO_CODE.put(stripSuffix(name), code);
                }
              }
            }
          }
          if (LOADED_DISTRICTS_BY_CITY != null) {
            for (Map.Entry<String, List<Map<String, String>>> e : LOADED_DISTRICTS_BY_CITY.entrySet()) {
              List<Map<String, String>> ds = e.getValue();
              if (ds != null) {
                for (Map<String, String> d : ds) {
                  String code = d.get("code");
                  String name = d.get("name");
                  DISTRICT_NAME_TO_CODE.put(name, code);
                  DISTRICT_NAME_TO_CODE.put(stripSuffix(name), code);
                }
              }
            }
          }
        }
      }
    } catch (Exception ignored) {
    }
  }

  // 把 JSON 数组转换成统一的代码-名称列表结构。
private static List<Map<String, String>> toList(JsonNode arr) {
    List<Map<String, String>> out = new ArrayList<>();
    if (arr != null && arr.isArray()) {
      for (JsonNode n : arr) {
        out.add(map(n.get("code").asText(), n.get("name").asText()));
      }
    }
    return out;
  }

  // 把 JSON 对象转换成多级地区映射结构。
private static Map<String, List<Map<String, String>>> toMapList(JsonNode obj) {
    Map<String, List<Map<String, String>>> out = new HashMap<>();
    if (obj != null && obj.isObject()) {
      Iterator<String> it = obj.fieldNames();
      while (it.hasNext()) {
        String key = it.next();
        out.put(key, toList(obj.get(key)));
      }
    }
    return out;
  }

  // 注：静态内置示例已移除，现由 pca-code.json / regions.json 动态加载，避免重复与不一致

  @Operation(summary = "国家列表")
  @GetMapping("/region/countries")
  // 返回国家列表。
public List<Map<String, String>> countries() {
    return (LOADED_COUNTRIES != null && !LOADED_COUNTRIES.isEmpty()) ? LOADED_COUNTRIES : COUNTRIES;
  }

  @Operation(summary = "省/州列表")
  @GetMapping("/region/provinces")
  // 返回指定国家下的省级地区列表。
public List<Map<String, String>> provinces(@RequestParam(required = false) String country) {
    String c = (country == null || country.isBlank()) ? "CN" : country;
    if (LOADED_PROVINCES_BY_COUNTRY != null) {
      return LOADED_PROVINCES_BY_COUNTRY.getOrDefault(c, Collections.emptyList());
    }
    return PROVINCES_BY_COUNTRY.getOrDefault(c, Collections.emptyList());
  }

  @Operation(summary = "城市列表")
  @GetMapping("/region/cities")
  // 返回指定省份下的城市列表。
public List<Map<String, String>> cities(@RequestParam String province) {
    String key = normalizeProvinceKey(province);
    if (LOADED_CITIES_BY_PROVINCE != null) {
      return LOADED_CITIES_BY_PROVINCE.getOrDefault(key, Collections.emptyList());
    }
    return CITIES_BY_PROVINCE.getOrDefault(key, Collections.emptyList());
  }

  @Operation(summary = "区/县列表")
  @GetMapping("/region/districts")
  // 返回指定城市下的区县列表。
public List<Map<String, String>> districts(@RequestParam String city) {
    String key = normalizeCityKey(city);
    if (LOADED_DISTRICTS_BY_CITY != null) {
      return LOADED_DISTRICTS_BY_CITY.getOrDefault(key, Collections.emptyList());
    }
    return DISTRICTS_BY_CITY.getOrDefault(key, Collections.emptyList());
  }

  // 快速构造代码与名称映射对象。
private static Map<String, String> map(String code, String name) {
    Map<String, String> m = new HashMap<>();
    m.put("code", code);
    m.put("name", name);
    return m;
  }

  // 去掉省市区名称中的常见行政后缀。
private static String stripSuffix(String name) {
    if (name == null)
      return null;
    String n = name.trim();
    if (n.endsWith("省") || n.endsWith("市") || n.endsWith("区") || n.endsWith("县") || n.endsWith("自治区")
        || n.endsWith("特别行政区")) {
      if (n.endsWith("自治区") || n.endsWith("特别行政区"))
        return n;
      return n.substring(0, n.length() - 1);
    }
    return n;
  }

  // 规整省份查询键，兼容代码和名称两种输入。
private static String normalizeProvinceKey(String input) {
    if (input == null || input.isBlank())
      return input;
    String t = input.trim();
    if (LOADED_CITIES_BY_PROVINCE != null) {
      if (LOADED_CITIES_BY_PROVINCE.containsKey(t))
        return t;
      String code = PROVINCE_NAME_TO_CODE.getOrDefault(t, PROVINCE_NAME_TO_CODE.get(stripSuffix(t)));
      return code != null ? code : t;
    }
    return t;
  }

  // 规整城市查询键，兼容代码和名称两种输入。
private static String normalizeCityKey(String input) {
    if (input == null || input.isBlank())
      return input;
    String t = input.trim();
    if (LOADED_DISTRICTS_BY_CITY != null) {
      if (LOADED_DISTRICTS_BY_CITY.containsKey(t))
        return t;
      String code = CITY_NAME_TO_CODE.getOrDefault(t, CITY_NAME_TO_CODE.get(stripSuffix(t)));
      return code != null ? code : t;
    }
    return t;
  }
}
