package com.intern.taskmanagementsystem.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intern.taskmanagementsystem.dto.AuthDTO;
import com.intern.taskmanagementsystem.dto.IssueDTO;
import com.intern.taskmanagementsystem.dto.ProjectDTO;
import com.intern.taskmanagementsystem.entity.Role;
import com.intern.taskmanagementsystem.entity.User;
import com.intern.taskmanagementsystem.enums.IssuePriority;
import com.intern.taskmanagementsystem.enums.IssueStatus;
import com.intern.taskmanagementsystem.repository.ProjectRepository;
import com.intern.taskmanagementsystem.repository.RoleRepository;
import com.intern.taskmanagementsystem.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IssueFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String testEmail;
    private final String rawPassword = "Password@123";

    @BeforeEach
    void setUp() {
        testEmail = "flow.admin+" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role must exist from Flyway seed"));

        User adminUser = User.builder()
                .email(testEmail)
                .fullName("Integration Admin")
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(adminRole)
                .emailVerified(true)
                .isLocked(false)
                .build();
        userRepository.save(adminUser);
    }

    @Test
    @DisplayName("End-to-end: Login -> Auth guard -> Create Project -> Create Issue -> Change Status -> Stale version trả 409")
    void endToEndIssueLifecycleAndOptimisticLockConflict() throws Exception {
        // 1. Truy cập API bảo vệ không có token -> 401 Unauthorized
        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isUnauthorized());

        // 2. Đăng nhập lấy accessToken
        AuthDTO.LoginRequest loginReq = new AuthDTO.LoginRequest(testEmail, rawPassword, null, null);
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();

        // 3. Tạo Project mới
        String projectKey = "FL" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        ProjectDTO.CreateRequest projectReq = new ProjectDTO.CreateRequest(
                projectKey, "Integration Flow Project", "Test flow project"
        );
        MvcResult projectResult = mockMvc.perform(post("/api/projects")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(projectReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key", is(projectKey)))
                .andReturn();

        Long projectId = objectMapper.readTree(projectResult.getResponse().getContentAsString()).get("id").asLong();

        try {
            // 4. Tạo Issue mới trong Project
            IssueDTO.CreateRequest issueReq = new IssueDTO.CreateRequest();
            issueReq.setTitle("Integration Test Task");
            issueReq.setDescription("End-to-end lifecycle verification");
            issueReq.setPriority(IssuePriority.HIGH);

            MvcResult issueResult = mockMvc.perform(post("/api/projects/" + projectId + "/issues")
                            .header("Authorization", "Bearer " + accessToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(issueReq)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.issueKey", startsWith(projectKey + "-")))
                    .andExpect(jsonPath("$.version", is(0)))
                    .andReturn();

            Long issueId = objectMapper.readTree(issueResult.getResponse().getContentAsString()).get("id").asLong();

            // 5. Đổi trạng thái hợp lệ với version = 0 -> 200 OK, version tăng lên 1
            IssueDTO.ChangeStatusRequest changeReq = new IssueDTO.ChangeStatusRequest(IssueStatus.IN_PROGRESS, 0L);
            mockMvc.perform(patch("/api/projects/" + projectId + "/issues/" + issueId + "/status")
                            .header("Authorization", "Bearer " + accessToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(changeReq)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status", is("IN_PROGRESS")))
                    .andExpect(jsonPath("$.version", is(1)));

            // 6. Gửi lại request với version cũ (0) -> 409 Conflict
            IssueDTO.ChangeStatusRequest staleReq = new IssueDTO.ChangeStatusRequest(IssueStatus.REVIEW, 0L);
            mockMvc.perform(patch("/api/projects/" + projectId + "/issues/" + issueId + "/status")
                            .header("Authorization", "Bearer " + accessToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(staleReq)))
                    .andExpect(status().isConflict());
        } finally {
            projectRepository.deleteById(projectId);
        }
    }
}
