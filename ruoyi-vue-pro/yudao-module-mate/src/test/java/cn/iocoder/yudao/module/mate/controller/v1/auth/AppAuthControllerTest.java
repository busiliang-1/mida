package cn.iocoder.yudao.module.mate.controller.v1.auth;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.AuthRecordDO;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AppAuthControllerTest {

    private AuthService authService;
    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(7L).setUserType(UserTypeEnum.MEMBER.getValue()),
                new MockHttpServletRequest());
        authService = mock(AuthService.class);
        AppAuthController controller = new AppAuthController();
        ReflectionTestUtils.setField(controller, "authService", authService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void refreshReadsTokenFromJsonBody() throws Exception {
        OAuth2AccessTokenDO token = new OAuth2AccessTokenDO();
        token.setUserId(7L);
        token.setAccessToken("access");
        token.setRefreshToken("refresh");
        token.setExpiresTime(LocalDateTime.of(2026, 1, 1, 12, 0));
        when(authService.refreshToken(anyString())).thenReturn(token);

        mockMvc.perform(post("/api/v1/auth/sessions/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("access"));
    }

    @Test
    void refreshRejectsTokenInQueryString() throws Exception {
        mockMvc.perform(post("/api/v1/auth/sessions/refresh")
                        .param("refreshToken", "refresh"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verificationProgressDoesNotExposeSensitiveFields() throws Exception {
        AuthRecordDO record = AuthRecordDO.builder()
                .recordId(10L).userId(7L).authType(2).authLevel(3)
                .materialDigest("private-digest").reportNo("private-report")
                .verifyChannel("MANUAL").verifyResult(3).operator("admin")
                .build();
        when(authService.getAuthRecord(7L, 10L)).thenReturn(record);

        mockMvc.perform(get("/api/v1/auth/verifications/{recordId}", 10L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recordId").value(10))
                .andExpect(jsonPath("$.data.authType").value(2))
                .andExpect(jsonPath("$.data.authLevel").value(3))
                .andExpect(jsonPath("$.data.verifyResult").value(3))
                .andExpect(jsonPath("$.data.materialDigest").doesNotExist())
                .andExpect(jsonPath("$.data.reportNo").doesNotExist())
                .andExpect(jsonPath("$.data.operator").doesNotExist());
    }
}
