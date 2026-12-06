package com.gilchingu.saved;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.gilchingu.auth.LoginMember;

import jakarta.validation.Valid;

@RestController
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    /** 첫 로그인 뒤: 이 기기에 저장해 둔 이동 조건·설정·장소·경로·최근 경로를 계정으로 옮긴다. */
    @PostMapping("/api/me/import")
    public ImportService.ImportResult importDeviceData(@AuthenticationPrincipal Jwt jwt,
                                                       @Valid @RequestBody ImportService.ImportRequest request) {
        return importService.importDeviceData(LoginMember.id(jwt), request);
    }
}
