package com.smartlearing.smartlearning.modules.social.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;
/**
 * 文件说明：社交模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "社交：关注/拉黑")
@RestController
@RequestMapping("/api/user")
public class SocialController {

  private final com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper followMapper;
  private final com.smartlearing.smartlearning.modules.user.dao.UserBlockMapper blockMapper;
  private final NotificationService notificationService;
  private final com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper;
  private final SimpMessagingTemplate messagingTemplate;

  public SocialController(
      com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper followMapper,
      com.smartlearing.smartlearning.modules.user.dao.UserBlockMapper blockMapper,
      NotificationService notificationService,
      com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper,
      SimpMessagingTemplate messagingTemplate) {
    this.followMapper = followMapper;
    this.blockMapper = blockMapper;
    this.notificationService = notificationService;
    this.userMapper = userMapper;
    this.messagingTemplate = messagingTemplate;
  }

  // 判断指定用户是否已拉黑另一个用户。
  private boolean hasBlocked(Long userId, Long blockedUserId) {
    if (userId == null || blockedUserId == null || userId <= 0 || blockedUserId <= 0) {
      return false;
    }

    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> qw = new QueryWrapper<>();
    qw.eq("user_id", userId).eq("blocked_user_id", blockedUserId);
    Long count = blockMapper.selectCount(qw);
    return count != null && count > 0;
  }

  // 在拉黑状态发生变化后，向双方推送实时提示，方便消息页立即刷新状态。
  private void notifyPrivateBlockChanged(Long operatorId, Long peerId, String action) {
    if (operatorId == null || peerId == null || operatorId <= 0 || peerId <= 0) {
      return;
    }

    Map<String, Object> actorPayload = new HashMap<>();
    actorPayload.put("code", "PRIVATE_CHAT_BLOCK_CHANGED");
    actorPayload.put("peerId", peerId);
    actorPayload.put("operatorId", operatorId);
    actorPayload.put("action", action);
    actorPayload.put("blockedByMe", hasBlocked(operatorId, peerId));
    actorPayload.put("blockedByPeer", hasBlocked(peerId, operatorId));
    actorPayload.put(
        "message",
        "blocked".equals(action)
            ? "你已拉黑对方，新的私聊消息将被拦截。"
            : "你已解除拉黑，私聊功能已恢复。"
    );
    messagingTemplate.convertAndSendToUser(String.valueOf(operatorId), "/queue/errors", actorPayload);

    Map<String, Object> peerPayload = new HashMap<>();
    peerPayload.put("code", "PRIVATE_CHAT_BLOCK_CHANGED");
    peerPayload.put("peerId", operatorId);
    peerPayload.put("operatorId", operatorId);
    peerPayload.put("action", action);
    peerPayload.put("blockedByMe", hasBlocked(peerId, operatorId));
    peerPayload.put("blockedByPeer", hasBlocked(operatorId, peerId));
    peerPayload.put(
        "message",
        "blocked".equals(action)
            ? "对方已将你拉黑，当前私聊已暂停。"
            : "对方已解除拉黑，当前私聊已恢复。"
    );
    messagingTemplate.convertAndSendToUser(String.valueOf(peerId), "/queue/errors", peerPayload);
  }

  @Operation(summary = "关注用户")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/follow")
  // 关注指定用户，并同步双方关注/粉丝计数。
  public boolean follow(@PathVariable Long id, Authentication auth) {
    try {
      Long me = Long.parseLong(auth.getName());
      if (me.equals(id))
        return true;

      // 濠电姷顣藉Σ鍛村磻閳ь剟鏌涚€ｎ偅宕岄柡宀嬬磿娴狅妇鎷犻幓鎺懶戞繝鐢靛仩瀵捇宕￠崘宸殨濞寸姴顑呴悙濠囨煃閸濆嫬鈧懓鈻撻姀銈嗏拺閻熸瑥瀚亸锕傛煛閳ь剟宕￠悙宥忕秮楠炴牗鎷呭灞濇洟姊洪幐搴㈢５闁稿鎹囬弻锝嗗箠闁告梹鍨甸悾?
      var targetUser = userMapper.selectById(id);
      if (targetUser == null || targetUser.getIsDeleted() == 1) {
        throw new RuntimeException("Target user does not exist");
      }

      // 濠德板€楁慨鐑藉磻濞戙垹纾瑰┑鐘崇閸嬨倝鏌熸潏鍓х暠缂佺姷鏁婚弻鐔兼倻濡櫣浠撮悗?
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw = new QueryWrapper<>();
      qw.eq("user_id", me).eq("follow_user_id", id);
      com.smartlearing.smartlearning.modules.user.entity.UserFollow existed = followMapper.selectOne(qw);
      if (existed == null) {
        com.smartlearing.smartlearning.modules.user.entity.UserFollow x = new com.smartlearing.smartlearning.modules.user.entity.UserFollow();
        x.setUserId(me);
        x.setFollowUserId(id);
        try {
          followMapper.insert(x);
        } catch (Exception e) {
          System.err.println("闂傚倷鑳堕…鍫㈡崲濡も偓閳诲秹寮撮姀鐘崇€梺缁樺姇閹碱偆绮婚悽鍛婄厵闁绘垶锚閻忋儳鈧鍠栭崯鍧椻€﹂崸妤€绠氶柟娈垮枤缂堥亶鏌? " + e.getMessage());
        }
        // 闂傚倸鍊风欢锟犲磻閸涱収娼╅柕濞炬櫆閸?
        try {
          notificationService.notifyFollow(me, id);
        } catch (Exception e) {
          System.err.println("闂傚倷鑳堕…鍫㈡崲濡も偓閳诲秹寮撮姀鐘崇€梺缁樺姉閸庛倝鎮炵紒妯诲弿婵☆垰銇橀崥顐︽煕濞嗗苯浜炬繝鐢靛О閸ㄦ椽宕曢懖鈺佸灊闁告挆鍕瀭? " + e.getMessage());
        }
      }
      // 闂傚倷绀侀幖顐﹀疮閻楀牊鍙忓Δ锝呭枤閺佸﹪鏌熸潏鍓х暠闁告瑥锕ラ妵鍕冀閵娧屾殹闂佺楠搁敃锕傚焵椤掑倹鍤€闁圭寽銈冧汗闁告劦鍠楅崑銈夋煏婵炵偓娅呴柟鐟扮埣閺屾洘绻涢崹顔煎閻熸粍澹嗘慨椋庢閹烘鏁嶆繛鍡樺灣鐟曞棛绱撴担浠嬪摵缂佽鐗嗛悾鐑藉箹娴ｅ摜鍊為悷婊冪箻瀹曨剟濡搁妷鍐嚀椤劑宕橀埡浣规暘闂備線娼уΛ妤呭疮閺夋埈鍤曟い鎰堕檮閸嬪鏌涢锝囩畼闁靛牞绠撳娲传閸曨厜婊堟煃瑜滈崜娆撳疮閸喒鏋嶆繛鍡樻尰閻撴洘绻涢崱妤冪婵犫偓娴煎瓨鐓涚€光偓閳ь剟宕伴幘璇茬閻庯綆鍠栭悞娲煕閹般劍娅嗘い鏂跨Ч濮婃椽骞愭惔锝傛婵犻潧鍊瑰濠氬箲閵忕媭娼╅弶鍫涘妼閻濈増绻涙潏鍓у埌闁硅姤绮撻幃楣冩偨閻㈢數锛滃┑鐐村灦閿曗晛危妞嬪海纾奸柡鍐ｅ亾闁瑰憡濞婇獮?
      reconcileFollowCounters(me, id);
      return true;
    } catch (Exception e) {
      System.err.println("闂傚倷鑳堕…鍫㈡崲濡も偓閳诲秹寮撮姀鐘崇€梺缁樺姇閹碱偆绮婚懖鈹惧亾楠炲灝鍔氶悗姘煎枤缁瑦绻濋崒銈囧數闂佽鍨辨竟鍡欒姳閸ф鍋? " + e.getMessage());
      e.printStackTrace();
      throw new RuntimeException("闂傚倷鑳堕…鍫㈡崲濡も偓閳诲秹寮撮姀鐘崇€梺缁樺姇閹碱偆绮婚懖鈹惧亾楠炲灝鍔氶悗姘煎枤缁瑦绻濋崒銈囧數闂佽鍨辨竟鍡欒姳閸ф鍋? " + e.getMessage());
    }
  }

  @Operation(summary = "取消关注用户")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}/follow")
  // 取消关注指定用户，并同步双方计数。
  public boolean unfollow(@PathVariable Long id, Authentication auth) {
    try {
      Long me = Long.parseLong(auth.getName());
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw = new QueryWrapper<>();
      qw.eq("user_id", me).eq("follow_user_id", id);
      int del = followMapper.delete(qw);
      // 闂傚倷鑳剁涵鍫曞疾閻愬樊娴栭柕濞у棗小濡炪倖甯掗崐褰掑磻濮椻偓閺屾洘绻濊箛娑欘€嶅┑鐐茬墕閻栧ジ寮婚悢鐑樺珰闁炽儴娅曢悘宥夋⒑缂佹﹩娈旈梺甯到閻ｅ嘲鈻庨幘鍐茶€垮┑掳鍊愰崑鎾绘煢閸愵亜鏋涢柡宀嬬節瀹曟帒顭ㄦ惔銏℃殲婵＄偑鍊栭幐濠氬箖閸屾凹鍤曟い鎰╁€栭弳婊勩亜閺傚灝鈷旀い锔规櫊濮婃椽宕崟顐ｆ婵犳鍣ｇ粻鏍€佸▎鎾崇闁挎洍鍋撻柛娆忥攻閵囧嫰寮介妸褜鏆￠梺绋块閿曨亪寮诲☉銏犵闁哄倸绨遍弸鍛攽閻愬弶鍣归梺甯秮閻涱喚鈧綆鍠栫粻娑欍亜閹哄棗浜惧銈庡亞婵炩偓闁?
      reconcileFollowCounters(me, id);
      return true;
    } catch (Exception e) {
      System.err.println("闂傚倷绀侀幉锟犳偡閿曞倹鍋嬫俊銈呭暟閻捇鏌ｉ幋锝嗩棄缂佲偓閸岀偞鐓ｉ煫鍥风到娴滄繈鏌￠崱妤冨ⅵ闁哄瞼鍠栧畷褰掝敊閹锋﹫绱曠槐鎾愁吋閸℃ǚ鎷归悗鍨緲鐎氼厼顭囪箛娑辨晝闁? " + e.getMessage());
      e.printStackTrace();
      throw new RuntimeException("闂傚倷绀侀幉锟犳偡閿曞倹鍋嬫俊銈呭暟閻捇鏌ｉ幋锝嗩棄缂佲偓閸岀偞鐓ｉ煫鍥风到娴滄繈鏌￠崱妤冨ⅵ闁哄瞼鍠栧畷褰掝敊閹锋﹫绱曠槐鎾愁吋閸℃ǚ鎷归悗鍨緲鐎氼厼顭囪箛娑辨晝闁? " + e.getMessage());
    }
  }

  @Operation(summary = "设置备注")
  @PreAuthorize("isAuthenticated()")
  @PutMapping("/{id}/remark")
  // 为已关注用户设置备注名。
  public Map<String, Object> setRemark(
      @PathVariable Long id,
      @RequestBody Map<String, String> request,
      Authentication auth) {
    try {
      Long me = Long.parseLong(auth.getName());
      String remark = request.get("remark");
      
      // 闂傚倷绀侀幖顐ゆ偖椤愶箑纾块柛娆忣槺閻濊埖鎱ㄥ璇蹭壕閻庤娲橀〃濠囧箹瑜版帩鏁冮柨婵嗘閻ｅジ姊绘担渚劸缂佺粯鍔楁竟鏇㈩敇閵忥紕鍔?
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw = new QueryWrapper<>();
      qw.eq("user_id", me).eq("follow_user_id", id);
      com.smartlearing.smartlearning.modules.user.entity.UserFollow follow = followMapper.selectOne(qw);
      
      if (follow == null) {
        throw new RuntimeException("Please follow the user first");
      }
      
      // 闂傚倷绀侀幖顐⒚洪妶澶嬪仱闁靛ň鏅涢拑鐔封攽閻樻彃鏆欑紒鍓佸仱閺屾盯濡烽敐鍛瀴闂?
      follow.setRemark(remark);
      followMapper.updateById(follow);
      
      Map<String, Object> result = new HashMap<>();
      result.put("success", true);
      result.put("remark", remark);
      return result;
    } catch (Exception e) {
      System.err.println("闂備浇宕垫慨宕囩矆娴ｈ娅犲ù鐘差儐閸嬵亪鏌涢埄鍏狀亞娆㈤悙鐑樼厱闁靛绲芥俊浠嬫煛閸℃澧曟い顓炴健楠炲棝骞嶉鍓у嫎闂? " + e.getMessage());
      e.printStackTrace();
      throw new RuntimeException("闂備浇宕垫慨宕囩矆娴ｈ娅犲ù鐘差儐閸嬵亪鏌涢埄鍏狀亞娆㈤悙鐑樼厱闁靛绲芥俊浠嬫煛閸℃澧曟い顓炴健楠炲棝骞嶉鍓у嫎闂? " + e.getMessage());
    }
  }

  @Operation(summary = "查询关注状态")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/{id}/follow/status")
  // 查询当前登录用户对目标用户的关注状态。
  public Map<String, Object> checkFollowStatus(@PathVariable Long id, Authentication auth) {
    Long me = Long.parseLong(auth.getName());

    // 濠电姷顣藉Σ鍛村磻閳ь剟鏌涚€ｎ偅宕岄柡宀嬬磿娴狅妇鎷犻幓鎺戭潥闂備焦鎮堕崝宥囧垝閹炬剚鍤曞ù鍏兼儗閺佸秵鎱ㄥ鍡楀箹闁告挶鍔戝铏圭矙鐠恒劎顔戝┑鐐叉噺濞茬喎顕ｉ锔藉€烽悗闈涘濞叉悂姊虹化鏇炲⒉妞ゃ劌绻樺畷鐢告偐缂佹鍘?
    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw1 = new QueryWrapper<>();
    qw1.eq("user_id", me).eq("follow_user_id", id);
    com.smartlearing.smartlearning.modules.user.entity.UserFollow myFollow = followMapper.selectOne(qw1);
    boolean isFollowing = myFollow != null;
    String remark = myFollow != null ? myFollow.getRemark() : null;

    // 濠电姷顣藉Σ鍛村磻閳ь剟鏌涚€ｎ偅宕岄柡宀嬬磿娴狅妇鎷犻幓鎺戭潛婵＄偑鍊栧ú锕傚闯閿濆拋鍤曟い鎺戝€归崰鍡涙煕閺囥劌鍔柨鏇炲€归悡鏇熸叏濡搫鈷旈柣锝変憾閺屾稑鈻嶇拠鎻掓殜闁哄鐗犻弻鏇熺箾閸喒鍋撳Δ鍛柈濠电姴娲﹂悡?
    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw2 = new QueryWrapper<>();
    qw2.eq("user_id", id).eq("follow_user_id", me);
    boolean isFollowedBy = followMapper.selectCount(qw2) > 0;

    Map<String, Object> result = new HashMap<>();
    result.put("isFollowing", isFollowing);
    result.put("isFollowedBy", isFollowedBy);
    result.put("isMutual", isFollowing && isFollowedBy);
    result.put("remark", remark);

    return result;
  }
  @Operation(summary = "拉黑用户")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/block")
  // 拉黑指定用户，阻止后续私聊或互动。
  public boolean block(@PathVariable Long id, Authentication auth) {
    Long me = Long.parseLong(auth.getName());
    if (me.equals(id)) {
      throw new IllegalArgumentException("Cannot block yourself");
    }

    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> existedQw = new QueryWrapper<>();
    existedQw.eq("user_id", me).eq("blocked_user_id", id);
    if (blockMapper.selectCount(existedQw) > 0) {
      return true;
    }

    com.smartlearing.smartlearning.modules.user.entity.UserBlock x = new com.smartlearing.smartlearning.modules.user.entity.UserBlock();
    x.setUserId(me);
    x.setBlockedUserId(id);
    int inserted = blockMapper.insert(x);
    if (inserted <= 0) {
      throw new RuntimeException("Block operation failed");
    }
    notifyPrivateBlockChanged(me, id, "blocked");
    return true;
  }

  @Operation(summary = "取消拉黑用户")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}/block")
  // 解除对指定用户的拉黑状态。
  public boolean unblock(@PathVariable Long id, Authentication auth) {
    Long me = Long.parseLong(auth.getName());
    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> qw = new QueryWrapper<>();
    qw.eq("user_id", me).eq("blocked_user_id", id);
    blockMapper.delete(qw);
    notifyPrivateBlockChanged(me, id, "unblocked");
    return true;
  }

  @Operation(summary = "查询拉黑状态")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/{id}/block/status")
  // 查询当前登录用户是否已拉黑目标用户。
  public Map<String, Object> checkBlockStatus(@PathVariable Long id, Authentication auth) {
    Long me = Long.parseLong(auth.getName());

    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> byMeQw = new QueryWrapper<>();
    byMeQw.eq("user_id", me).eq("blocked_user_id", id);
    boolean blockedByMe = blockMapper.selectCount(byMeQw) > 0;

    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> byPeerQw = new QueryWrapper<>();
    byPeerQw.eq("user_id", id).eq("blocked_user_id", me);
    boolean blockedByPeer = blockMapper.selectCount(byPeerQw) > 0;

    Map<String, Object> result = new HashMap<>();
    result.put("blockedByMe", blockedByMe);
    result.put("blockedByPeer", blockedByPeer);
    return result;
  }

  @Operation(summary = "获取黑名单列表")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/blocks")
  // 分页获取当前登录用户已经拉黑的用户列表。
  public Map<String, Object> getBlockedUsers(
      @RequestParam(required = false, defaultValue = "1") Integer page,
      @RequestParam(required = false, defaultValue = "20") Integer size,
      Authentication auth) {

    Long me = Long.parseLong(auth.getName());
    int safePage = Math.max(1, page == null ? 1 : page);
    int safeSize = Math.max(1, size == null ? 20 : size);
    int offset = (safePage - 1) * safeSize;

    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> blockQuery = new QueryWrapper<>();
    blockQuery.eq("user_id", me)
        .orderByDesc("id")
        .last("LIMIT " + offset + ", " + safeSize);

    List<com.smartlearing.smartlearning.modules.user.entity.UserBlock> blockList = blockMapper.selectList(blockQuery);
    List<Map<String, Object>> userList = new ArrayList<>();

    if (blockList != null && !blockList.isEmpty()) {
      List<Long> blockedUserIds = blockList.stream()
          .map(com.smartlearing.smartlearning.modules.user.entity.UserBlock::getBlockedUserId)
          .filter(Objects::nonNull)
          .toList();

      if (!blockedUserIds.isEmpty()) {
        QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.User> userQuery = new QueryWrapper<>();
        userQuery.in("id", blockedUserIds).eq("is_deleted", 0);
        List<com.smartlearing.smartlearning.modules.user.entity.User> users = userMapper.selectList(userQuery);

        Map<Long, com.smartlearing.smartlearning.modules.user.entity.User> userMap = new HashMap<>();
        for (com.smartlearing.smartlearning.modules.user.entity.User user : users) {
          if (user != null && user.getId() != null) {
            userMap.put(user.getId(), user);
          }
        }

        for (com.smartlearing.smartlearning.modules.user.entity.UserBlock block : blockList) {
          Long blockedUserId = block == null ? null : block.getBlockedUserId();
          if (blockedUserId == null) {
            continue;
          }

          com.smartlearing.smartlearning.modules.user.entity.User user = userMap.get(blockedUserId);
          if (user == null) {
            continue;
          }

          Map<String, Object> userInfo = new HashMap<>();
          userInfo.put("id", user.getId());
          userInfo.put("username", user.getUsername());
          userInfo.put("nickname", user.getNickname());
          userInfo.put("avatar", user.getAvatar());
          userInfo.put("bio", user.getBio());
          userInfo.put("followerCount", user.getFollowerCount());
          userInfo.put("followCount", user.getFollowCount());
          userList.add(userInfo);
        }
      }
    }

    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> countQuery = new QueryWrapper<>();
    countQuery.eq("user_id", me);
    Long total = blockMapper.selectCount(countQuery);

    Map<String, Object> result = new HashMap<>();
    result.put("list", userList);
    result.put("total", total == null ? 0L : total);
    result.put("page", safePage);
    result.put("size", safeSize);
    result.put("hasMore", (long) safePage * safeSize < (total == null ? 0L : total));
    return result;
  }

  @Operation(summary = "获取关注列表")
  @GetMapping("/{id}/following")
  // 分页获取当前用户关注的人列表。
  public Map<String, Object> getFollowingList(
      @PathVariable Long id,
      @RequestParam(required = false, defaultValue = "1") Integer page,
      @RequestParam(required = false, defaultValue = "20") Integer size) {

    try {
      // 闂傚倷绀侀幉锛勬暜閹烘嚦娑樷攽鐎ｎ€儱顭块懜闈涘闁藉啰鍠栭弻鏇熷緞濡厧甯ラ梺鎼炲€曠€氫即寮诲☉婊呯杸婵﹩鍘捐ぐ褔姊烘潪鎷屽厡闁稿鍊曢悾宄邦潩椤戔晜妫冨畷鐔煎煘閹傚?
      int offset = (page - 1) * size;
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw = new QueryWrapper<>();
      qw.eq("user_id", id)
          .orderByDesc("create_time")
          .last("LIMIT " + offset + ", " + size);

      List<com.smartlearing.smartlearning.modules.user.entity.UserFollow> followList = followMapper.selectList(qw);

      // 闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷銏℃珕闁稿鐗楅妵鍕箛閳轰胶浠奸悷婊勫婵數鎹㈠☉娆忕窞闁割偅绻傞‖瀣⒑鏉炰即妾烽柛濠冪箞閻涱喚鈧綆鍋掑Σ褰掑箹濞ｎ剙鐏柡鍡欏█閺岋綁鎮╅崣澶屻偒婵犵鈧櫕宸濋柛鎺撳笩缁犳盯寮崒妤佹暤闂備焦鏋奸弲娑㈠疮閳哄啯顫?
      List<Map<String, Object>> userList = new ArrayList<>();
      if (!followList.isEmpty()) {
        List<Long> followUserIds = followList.stream()
            .map(com.smartlearing.smartlearning.modules.user.entity.UserFollow::getFollowUserId)
            .collect(Collectors.toList());

        QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.User> userQw = new QueryWrapper<>();
        userQw.in("id", followUserIds).eq("is_deleted", 0);
        List<com.smartlearing.smartlearning.modules.user.entity.User> users = userMapper.selectList(userQw);

        for (com.smartlearing.smartlearning.modules.user.entity.User user : users) {
          Map<String, Object> userInfo = new HashMap<>();
          userInfo.put("id", user.getId());
          userInfo.put("username", user.getUsername());
          userInfo.put("nickname", user.getNickname());
          userInfo.put("avatar", user.getAvatar());
          userInfo.put("bio", user.getBio());
          userInfo.put("followerCount", user.getFollowerCount());
          userInfo.put("followCount", user.getFollowCount());

          // 闂傚倷鑳堕幊鎾绘倶濮樿泛纾块柟鎯版閺勩儳鈧厜鍋撻柍褜鍓熼崺鈧い鎺戝€归弳鈺呮煙閾忣偅灏甸柤娲憾瀵濡烽敃鈧崜顓㈡⒑閸涘﹥澶勯柛瀣閵囨劙鎮╁畷鍥╊啎婵犮垼娉涢悧鍡樹繆閼恒儰绻嗛柣鎰絻閳ь剙鐏濋～蹇旂節濮橆剛楠囬梺鐟邦嚟閸嬫盯顢旈娑氱瘈闁靛骏绲剧涵鐐箾鐠囇呯暤鐎?
          Optional<com.smartlearing.smartlearning.modules.user.entity.UserFollow> follow = followList.stream()
              .filter(f -> f.getFollowUserId().equals(user.getId()))
              .findFirst();
          if (follow.isPresent()) {
            userInfo.put("followTime", follow.get().getCreateTime());
            userInfo.put("remark", follow.get().getRemark());
          }

          userList.add(userInfo);
        }
      }

      // 闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷顔煎缂佺姵鍨圭槐鎾存媴閼测剝鍨甸埢?
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> countQw = new QueryWrapper<>();
      countQw.eq("user_id", id);
      Long total = followMapper.selectCount(countQw);

      Map<String, Object> result = new HashMap<>();
      result.put("list", userList);
      result.put("total", total);
      result.put("page", page);
      result.put("size", size);
      result.put("hasMore", (long) page * size < total);

      return result;
    } catch (Exception e) {
      System.err.println("闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷顔煎缂佲偓閸岀偞鐓ｉ煫鍥风到娴滄繈鏌￠崱妤冨ⅵ闁哄本鐩獮鎺楀箼閸愨晝鏆梻渚€娼уΛ妤呭疮椤栨凹鍤楅柛鏇ㄥ墯缂嶅洦銇勯幇鈺佸壘? " + e.getMessage());
      e.printStackTrace();
      throw new RuntimeException("闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷顔煎缂佲偓閸岀偞鐓ｉ煫鍥风到娴滄繈鏌￠崱妤冨ⅵ闁哄本鐩獮鎺楀箼閸愨晝鏆梻渚€娼уΛ妤呭疮椤栨凹鍤楅柛鏇ㄥ墯缂嶅洦銇勯幇鈺佸壘? " + e.getMessage());
    }
  }

  @Operation(summary = "获取粉丝列表")
  @GetMapping("/{id}/followers")
  // 分页获取当前用户的粉丝列表。
  public Map<String, Object> getFollowersList(
      @PathVariable Long id,
      @RequestParam(required = false, defaultValue = "1") Integer page,
      @RequestParam(required = false, defaultValue = "20") Integer size) {

    try {
      // 闂傚倷绀侀幉锛勬暜閹烘嚦娑樷攽鐎ｎ€儱顭块懜闈涘闁藉啰鍠栭弻鏇熷緞濡厧甯ラ梺鎼炲€曠€氼喚妲愰幒妤婃晩缁炬媽椴稿暩缂傚倷鐒﹂〃鎰礊娴ｅ摜鏆︽慨姗嗗劦閺冨牆绀嬮柍瑙勫劤娴?
      int offset = (page - 1) * size;
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> qw = new QueryWrapper<>();
      qw.eq("follow_user_id", id)
          .orderByDesc("create_time")
          .last("LIMIT " + offset + ", " + size);

      List<com.smartlearing.smartlearning.modules.user.entity.UserFollow> followerList = followMapper.selectList(qw);

      // 闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷銏℃珔闁搞劍绻傞…璺ㄦ崉娓氼垱楔濡炪倖鍔欑粻鏍蓟閿濆缍栨い鎺嗗亾濠碘€茬矙閺屾盯鍩￠崒婊勫垱闂佽鍨伴崯鏉戠暦閻旂⒈鏁嬮柛娑卞幗閻や胶绱撻崒姘偓椋庣矆娴ｈ倽娑㈠籍閳ь剛绮氭潏銊х瘈闁搞儜鍛殺?
      List<Map<String, Object>> userList = new ArrayList<>();
      if (!followerList.isEmpty()) {
        List<Long> followerUserIds = followerList.stream()
            .map(com.smartlearing.smartlearning.modules.user.entity.UserFollow::getUserId)
            .collect(Collectors.toList());

        QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.User> userQw = new QueryWrapper<>();
        userQw.in("id", followerUserIds).eq("is_deleted", 0);
        List<com.smartlearing.smartlearning.modules.user.entity.User> users = userMapper.selectList(userQw);

        for (com.smartlearing.smartlearning.modules.user.entity.User user : users) {
          Map<String, Object> userInfo = new HashMap<>();
          userInfo.put("id", user.getId());
          userInfo.put("username", user.getUsername());
          userInfo.put("nickname", user.getNickname());
          userInfo.put("avatar", user.getAvatar());
          userInfo.put("bio", user.getBio());
          userInfo.put("followerCount", user.getFollowerCount());
          userInfo.put("followCount", user.getFollowCount());

          // 闂傚倷鑳堕幊鎾绘倶濮樿泛纾块柟鎯版閺勩儳鈧厜鍋撻柍褜鍓熼崺鈧い鎺戝€归弳鈺呮煙閾忣偅灏甸柤娲憾瀵濡烽敃鈧崜顓㈡⒑閸涘﹥澶勯柛瀣閵囨劙鎮╁畷鍥╊啎婵犮垼娉涢悧鍡樹繆閼恒儰绻嗛柣鎰絻閳ь剙鐏濋～?
          Optional<com.smartlearing.smartlearning.modules.user.entity.UserFollow> follow = followerList.stream()
              .filter(f -> f.getUserId().equals(user.getId()))
              .findFirst();
          if (follow.isPresent()) {
            userInfo.put("followTime", follow.get().getCreateTime());
          }

          userList.add(userInfo);
        }
      }

      // 闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷顔煎缂佺姵鍨圭槐鎾存媴閼测剝鍨甸埢?
      QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> countQw = new QueryWrapper<>();
      countQw.eq("follow_user_id", id);
      Long total = followMapper.selectCount(countQw);

      Map<String, Object> result = new HashMap<>();
      result.put("list", userList);
      result.put("total", total);
      result.put("page", page);
      result.put("size", size);
      result.put("hasMore", (long) page * size < total);

      return result;
    } catch (Exception e) {
      System.err.println("闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷銏℃珔闁搞劍绻傞…璺ㄦ崉娓氼垱楔濡炪倖鍔欑粻鏍蓟濞戙垹绠抽柟鍨暞閻ｄ粙姊洪棃娑欘棞闁哥噥鍨伴銉╁礋椤掍胶绉跺銈嗗姂閸? " + e.getMessage());
      e.printStackTrace();
      throw new RuntimeException("闂傚倷绀侀崥瀣磿閹惰棄搴婇柤鑹扮堪娴滃綊鏌涢妷銏℃珔闁搞劍绻傞…璺ㄦ崉娓氼垱楔濡炪倖鍔欑粻鏍蓟濞戙垹绠抽柟鍨暞閻ｄ粙姊洪棃娑欘棞闁哥噥鍨伴銉╁礋椤掍胶绉跺銈嗗姂閸? " + e.getMessage());
    }
  }

  // 重算并修正双方的关注数和粉丝数。
  private void reconcileFollowCounters(Long me, Long targetId) {
    // me 闂傚倷鐒﹂惇褰掑礉瀹€鈧埀顒佸嚬閸撶喎鐣烽敐鍫Щ闂佸磭绮Λ鍐╀繆閹间焦鏅滈柤鎭掑労閸熲偓
    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> c1 = new QueryWrapper<>();
    c1.eq("user_id", me);
    Long meFollowCnt = followMapper.selectCount(c1);
    var meU = userMapper.selectById(me);
    if (meU != null) {
      meU.setFollowCount(meFollowCnt == null ? 0 : meFollowCnt.intValue());
      userMapper.updateById(meU);
    }
    // target 闂傚倷鐒﹂惇褰掑礉瀹€鈧埀顒佸嚬閸ｏ綁骞嗗畝鍕倞闁靛ě鈧弸鏍р攽閻樼粯娑ф繛璇х畱閳?
    QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> c2 = new QueryWrapper<>();
    c2.eq("follow_user_id", targetId);
    Long targetFollowerCnt = followMapper.selectCount(c2);
    var target = userMapper.selectById(targetId);
    if (target != null) {
      target.setFollowerCount(targetFollowerCnt == null ? 0 : targetFollowerCnt.intValue());
      userMapper.updateById(target);
    }
  }
}
