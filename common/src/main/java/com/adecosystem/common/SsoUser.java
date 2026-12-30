package com.adecosystem.common;

public class SsoUser {

    private String uid;
    private String nickname;
    private String avatarUrl;

    public SsoUser() {
    }

    public SsoUser(String uid, String nickname, String avatarUrl) {
        this.uid = uid;
        this.nickname = nickname;
        this.avatarUrl = avatarUrl;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }
}
