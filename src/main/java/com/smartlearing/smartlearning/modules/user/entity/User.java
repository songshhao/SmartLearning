package com.smartlearing.smartlearning.modules.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
/**
 * 文件说明：用户 实体类，映射 用户模块的数据表记录。
 */

@Data
@TableName("user")
public class User {
  @TableId(type = IdType.AUTO)
  private Long id;
  private String username;
  private String password;
  private String email;
  private String phone;
  private String nickname;
  private String avatar;
  private String bio;
  private String backgroundImage;
  private String gender; // male/female/unknown
  private java.time.LocalDate birthday;
  private String country;
  private String province;
  private String city;
  private String district;
  private String occupation;
  private String school;
  private Integer followCount;
  private Integer followerCount;
  private Integer likedCollectCount;
  private LocalDateTime usernameLastModifiedAt;
  private LocalDateTime nicknameLastModifiedAt;
  private Integer status;
  private LocalDateTime createTime;
  private LocalDateTime updateTime;
  private Integer isDeleted;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getUsername() {
    return username;
  }

  public String getPassword() {
    return password;
  }

  public Integer getStatus() {
    return status;
  }

  public String getNickname() {
    return nickname;
  }

  public String getEmail() {
    return email;
  }

  public String getPhone() {
    return phone;
  }

  public LocalDateTime getUsernameLastModifiedAt() {
    return usernameLastModifiedAt;
  }

  public LocalDateTime getNicknameLastModifiedAt() {
    return nicknameLastModifiedAt;
  }

  public void setUsername(String username) {
    this.username = username;
  }

  public void setNickname(String nickname) {
    this.nickname = nickname;
  }

  public void setStatus(Integer status) {
    this.status = status;
  }

  public void setPassword(String password) {
    this.password = password;
  }

  public void setEmail(String email) {
    this.email = email;
  }

  public void setPhone(String phone) {
    this.phone = phone;
  }

  public void setUsernameLastModifiedAt(LocalDateTime usernameLastModifiedAt) {
    this.usernameLastModifiedAt = usernameLastModifiedAt;
  }

  public void setNicknameLastModifiedAt(LocalDateTime nicknameLastModifiedAt) {
    this.nicknameLastModifiedAt = nicknameLastModifiedAt;
  }

  public Integer getLikedCollectCount() {
    return likedCollectCount;
  }

  public void setLikedCollectCount(Integer likedCollectCount) {
    this.likedCollectCount = likedCollectCount;
  }

  public Integer getFollowCount() {
    return followCount;
  }

  public void setFollowCount(Integer followCount) {
    this.followCount = followCount;
  }

  public Integer getFollowerCount() {
    return followerCount;
  }

  public void setFollowerCount(Integer followerCount) {
    this.followerCount = followerCount;
  }

  public String getAvatar() {
    return avatar;
  }

  public void setAvatar(String avatar) {
    this.avatar = avatar;
  }

  public String getBackgroundImage() {
    return backgroundImage;
  }

  public void setBackgroundImage(String backgroundImage) {
    this.backgroundImage = backgroundImage;
  }

  public String getBio() {
    return bio;
  }

  public void setBio(String bio) {
    this.bio = bio;
  }

  public String getGender() {
    return gender;
  }

  public void setGender(String gender) {
    this.gender = gender;
  }

  public java.time.LocalDate getBirthday() {
    return birthday;
  }

  public void setBirthday(java.time.LocalDate birthday) {
    this.birthday = birthday;
  }

  public String getCountry() {
    return country;
  }

  public void setCountry(String country) {
    this.country = country;
  }

  public String getProvince() {
    return province;
  }

  public void setProvince(String province) {
    this.province = province;
  }

  public String getCity() {
    return city;
  }

  public void setCity(String city) {
    this.city = city;
  }

  public String getDistrict() {
    return district;
  }

  public void setDistrict(String district) {
    this.district = district;
  }

  public String getOccupation() {
    return occupation;
  }

  public void setOccupation(String occupation) {
    this.occupation = occupation;
  }

  public String getSchool() {
    return school;
  }

  public void setSchool(String school) {
    this.school = school;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public void setCreateTime(LocalDateTime createTime) {
    this.createTime = createTime;
  }

  public LocalDateTime getUpdateTime() {
    return updateTime;
  }

  public void setUpdateTime(LocalDateTime updateTime) {
    this.updateTime = updateTime;
  }

  public Integer getIsDeleted() {
    return isDeleted;
  }

  public void setIsDeleted(Integer isDeleted) {
    this.isDeleted = isDeleted;
  }
}
