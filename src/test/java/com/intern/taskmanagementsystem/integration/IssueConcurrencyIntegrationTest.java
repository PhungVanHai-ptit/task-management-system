package com.intern.taskmanagementsystem.integration;

import com.intern.taskmanagementsystem.dto.IssueDTO;
import com.intern.taskmanagementsystem.entity.Issue;
import com.intern.taskmanagementsystem.entity.Project;
import com.intern.taskmanagementsystem.entity.Role;
import com.intern.taskmanagementsystem.entity.User;
import com.intern.taskmanagementsystem.enums.IssuePriority;
import com.intern.taskmanagementsystem.enums.IssueStatus;
import com.intern.taskmanagementsystem.repository.IssueRepository;
import com.intern.taskmanagementsystem.repository.ProjectRepository;
import com.intern.taskmanagementsystem.repository.RoleRepository;
import com.intern.taskmanagementsystem.repository.UserRepository;
import com.intern.taskmanagementsystem.service.IssueService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class IssueConcurrencyIntegrationTest {

    @Autowired
    private IssueService issueService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private IssueRepository issueRepository;

    private User adminUser;
    private Project project;

    @BeforeEach
    void setUp() {
        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role must exist from Flyway seed"));

        String uniqueSuffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        adminUser = userRepository.save(User.builder()
                .email("conc.admin+" + uniqueSuffix.toLowerCase() + "@example.com")
                .fullName("Concurrency Admin")
                .passwordHash("encoded-pass")
                .role(adminRole)
                .emailVerified(true)
                .isLocked(false)
                .build());

        project = projectRepository.save(Project.builder()
                .key("CN" + uniqueSuffix)
                .name("Concurrency Test Project")
                .creator(adminUser)
                .build());
    }

    @Test
    @DisplayName("Tạo Issue đồng thời trên nhiều thread vẫn sinh issueKey duy nhất không trùng lặp")
    void concurrentCreateIssue_generatesUniqueSequentialKeys() throws Exception {
        int threadCount = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            final int index = i;
            tasks.add(() -> {
                readyLatch.countDown();
                startLatch.await();

                IssueDTO.CreateRequest req = new IssueDTO.CreateRequest();
                req.setTitle("Concurrent Issue " + index);
                req.setPriority(IssuePriority.MEDIUM);
                IssueDTO.Response created = issueService.createIssue(project.getId(), req, adminUser.getId());
                return created.getIssueKey();
            });
        }

        List<Future<String>> futures = new ArrayList<>();
        for (Callable<String> task : tasks) {
            futures.add(executor.submit(task));
        }

        assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
        startLatch.countDown();

        Set<String> generatedKeys = new HashSet<>();
        for (Future<String> future : futures) {
            generatedKeys.add(future.get(15, TimeUnit.SECONDS));
        }

        executor.shutdown();
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));

        assertEquals(threadCount, generatedKeys.size(), "Mỗi thread phải tạo được 1 issueKey duy nhất");
    }

    @Test
    @DisplayName("2 thread đổi trạng thái đồng thời với cùng version=0: đúng 1 thành công, 1 OptimisticLock")
    void concurrentChangeStatus_withSameVersion_onlyOneSucceeds() throws Exception {
        IssueDTO.CreateRequest createReq = new IssueDTO.CreateRequest();
        createReq.setTitle("Race Condition Target Issue");
        createReq.setPriority(IssuePriority.HIGH);
        IssueDTO.Response created = issueService.createIssue(project.getId(), createReq, adminUser.getId());
        Long issueId = created.getId();
        assertEquals(0L, created.getVersion());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        Callable<Boolean> task1 = () -> {
            readyLatch.countDown();
            startLatch.await();
            try {
                issueService.changeStatus(
                        issueId,
                        new IssueDTO.ChangeStatusRequest(IssueStatus.IN_PROGRESS, 0L),
                        adminUser.getId()
                );
                return true;
            } catch (ObjectOptimisticLockingFailureException ex) {
                return false;
            }
        };

        Callable<Boolean> task2 = () -> {
            readyLatch.countDown();
            startLatch.await();
            try {
                issueService.changeStatus(
                        issueId,
                        new IssueDTO.ChangeStatusRequest(IssueStatus.REVIEW, 0L),
                        adminUser.getId()
                );
                return true;
            } catch (ObjectOptimisticLockingFailureException ex) {
                return false;
            }
        };

        Future<Boolean> f1 = executor.submit(task1);
        Future<Boolean> f2 = executor.submit(task2);

        assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
        startLatch.countDown();

        boolean r1 = f1.get(15, TimeUnit.SECONDS);
        boolean r2 = f2.get(15, TimeUnit.SECONDS);

        executor.shutdown();
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));

        int successCount = (r1 ? 1 : 0) + (r2 ? 1 : 0);
        assertEquals(1, successCount, "Chỉ đúng 1 thread được phép thành công, thread còn lại phải nhận OptimisticLock");

        Issue updated = issueRepository.findById(issueId).orElseThrow();
        assertEquals(1L, updated.getVersion());
    }
}
