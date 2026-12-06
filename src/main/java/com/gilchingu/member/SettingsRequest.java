package com.gilchingu.member;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 설정 바꾸기. 보낸 값만 바뀐다. JSON 이름은 notify (자바 record 에서는 notify 를 이름으로 못 써서 notifyOn) */
public record SettingsRequest(FontSize fontSize, @JsonProperty("notify") Boolean notifyOn, Mobility mobility) {
}
