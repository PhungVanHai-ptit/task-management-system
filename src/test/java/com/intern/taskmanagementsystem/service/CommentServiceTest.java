package com.intern.taskmanagementsystem.service;

import com.intern.taskmanagementsystem.dto.CommentDTO;
import com.intern.taskmanagementsystem.dto.UserDTO;
import com.intern.taskmanagementsystem.entity.*;
import com.intern.taskmanagementsystem.enums.ImageEntityType;
import com.intern.taskmanagementsystem.enums.SystemRole;
import com.intern.taskmanagementsystem.mapper.CommentMapper;
import com.intern.taskmanagementsystem.repository.CommentRepository;
import com.intern.taskmanagementsystem.repository.IssueRepository;
import com.intern.taskmanagementsystem.repository.ProjectMemberRepository;
import com.intern.taskmanagementsystem.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepository;
    @Mock
    private IssueRepository issueRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private CommentMapper commentMapper;
    @Mock
    private ImageStorageService imageStorageService;

    @InjectMocks
    private CommentService commentService;

    private Project project;
    private Issue issue;
    private User userA;
    private User userB;
    private User userC;

    @BeforeEach
    void setUp() {
        Role userRole = new Role();
        userRole.setName(SystemRole.USER.name());

        project = new Project();
        project.setId(100L);

        issue = new Issue();
        issue.setId(1L);
        issue.setProject(project);
        issue.setIsPublic(true);

        userA = new User();
        userA.setId(10L);
        userA.setFullName("Nguyễn A");
        userA.setRole(userRole);

        userB = new User();
        userB.setId(20L);
        userB.setFullName("Trần B");
        userB.setRole(userRole);

        userC = new User();
        userC.setId(30L);
        userC.setFullName("Lê C");
        userC.setRole(userRole);
    }

    @Test
    void addComment_replyToRoot_setsParentAndReplyToUser() {
        Comment root = Comment.builder().issue(issue).author(userA).content("Root comment").build();
        root.setId(101L);

        when(issueRepository.findById(1L)).thenReturn(Optional.of(issue));
        when(userRepository.findById(20L)).thenReturn(Optional.of(userB));
        when(projectMemberRepository.findByProjectIdAndUserId(100L, 20L))
                .thenReturn(Optional.of(new ProjectMember()));
        when(commentRepository.findById(101L)).thenReturn(Optional.of(root));
        when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment saved = inv.getArgument(0);
            saved.setId(102L);
            return saved;
        });
        when(commentMapper.toCommentResponse(any(Comment.class))).thenAnswer(inv -> mapResponse(inv.getArgument(0)));
        when(imageStorageService.findAllByEntity(eq(ImageEntityType.COMMENT), anyLong())).thenReturn(List.of());
        when(imageStorageService.toImageResponseList(any())).thenReturn(List.of());

        CommentDTO.Response res = commentService.addComment(1L, new CommentDTO.CreateRequest("Reply 1", 101L), 20L);

        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(captor.capture());
        assertThat(captor.getValue().getParent().getId()).isEqualTo(101L);
        assertThat(captor.getValue().getReplyToUser().getId()).isEqualTo(10L);
        assertThat(captor.getValue().getReplyToComment().getId()).isEqualTo(101L);
        assertThat(res.getParentId()).isEqualTo(101L);
        assertThat(res.getReplyToUser().getId()).isEqualTo(10L);
        assertThat(res.getReplyTo()).isNotNull();
        assertThat(res.getReplyTo().getId()).isEqualTo(101L);
        assertThat(res.getReplyTo().getContentPreview()).isEqualTo("Root comment");
        assertThat(res.getReplyTo().isDeleted()).isFalse();
    }

    @Test
    void addComment_replyToLevel2_flattensToRootParentAndKeepsDirectReplyToUser() {
        Comment root = Comment.builder().issue(issue).author(userA).content("Root").build();
        root.setId(101L);

        Comment level2 = Comment.builder().issue(issue).author(userB).parent(root).replyToUser(userA).content("Reply 1").build();
        level2.setId(102L);

        when(issueRepository.findById(1L)).thenReturn(Optional.of(issue));
        when(userRepository.findById(30L)).thenReturn(Optional.of(userC));
        when(projectMemberRepository.findByProjectIdAndUserId(100L, 30L))
                .thenReturn(Optional.of(new ProjectMember()));
        when(commentRepository.findById(102L)).thenReturn(Optional.of(level2));
        when(commentRepository.save(any(Comment.class))).thenAnswer(inv -> {
            Comment saved = inv.getArgument(0);
            saved.setId(103L);
            return saved;
        });
        when(commentMapper.toCommentResponse(any(Comment.class))).thenAnswer(inv -> mapResponse(inv.getArgument(0)));
        when(imageStorageService.findAllByEntity(eq(ImageEntityType.COMMENT), anyLong())).thenReturn(List.of());
        when(imageStorageService.toImageResponseList(any())).thenReturn(List.of());

        CommentDTO.Response res = commentService.addComment(1L, new CommentDTO.CreateRequest("Reply to B", 102L), 30L);

        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(captor.capture());
        // Ép phẳng về comment gốc (101L) thay vì tạo cấp 3 (102L)
        assertThat(captor.getValue().getParent().getId()).isEqualTo(101L);
        // Nhưng vẫn ghi nhận đang trả lời trực tiếp userB (20L) và comment 102L
        assertThat(captor.getValue().getReplyToUser().getId()).isEqualTo(20L);
        assertThat(captor.getValue().getReplyToComment().getId()).isEqualTo(102L);
        assertThat(res.getParentId()).isEqualTo(101L);
        assertThat(res.getReplyToUser().getId()).isEqualTo(20L);
        assertThat(res.getReplyTo()).isNotNull();
        assertThat(res.getReplyTo().getId()).isEqualTo(102L);
        assertThat(res.getReplyTo().getAuthorName()).isEqualTo("Trần B");
        assertThat(res.getReplyTo().getContentPreview()).isEqualTo("Reply 1");
    }

    @Test
    void addComment_replyAcrossDifferentIssue_throwsIllegalArgument() {
        Issue otherIssue = new Issue();
        otherIssue.setId(999L);
        otherIssue.setProject(project);

        Comment foreignComment = Comment.builder().issue(otherIssue).author(userA).content("Other").build();
        foreignComment.setId(500L);

        when(issueRepository.findById(1L)).thenReturn(Optional.of(issue));
        when(userRepository.findById(20L)).thenReturn(Optional.of(userB));
        when(projectMemberRepository.findByProjectIdAndUserId(100L, 20L))
                .thenReturn(Optional.of(new ProjectMember()));
        when(commentRepository.findById(500L)).thenReturn(Optional.of(foreignComment));

        assertThatThrownBy(() -> commentService.addComment(1L, new CommentDTO.CreateRequest("Hack", 500L), 20L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("công việc khác");
    }

    @Test
    void listComments_groupsRepliesUnderRootComments() {
        Comment root1 = Comment.builder().issue(issue).author(userA).content("Root 1").build();
        root1.setId(1L);
        Comment reply1 = Comment.builder().issue(issue).author(userB).parent(root1).replyToUser(userA).replyToComment(root1).content("Reply 1").build();
        reply1.setId(2L);
        Comment root2 = Comment.builder().issue(issue).author(userC).content("Root 2").build();
        root2.setId(3L);
        Comment reply2 = Comment.builder().issue(issue).author(userA).parent(root1).replyToUser(userB).replyToComment(null).content("Reply 2 (target deleted)").build();
        reply2.setId(4L);

        when(issueRepository.findById(1L)).thenReturn(Optional.of(issue));
        when(commentRepository.findByIssueIdOrderByCreatedAtAsc(1L))
                .thenReturn(List.of(root1, reply1, root2, reply2));
        when(commentMapper.toCommentResponse(any(Comment.class))).thenAnswer(inv -> mapResponse(inv.getArgument(0)));
        when(imageStorageService.findAllByEntity(eq(ImageEntityType.COMMENT), anyLong())).thenReturn(List.of());
        when(imageStorageService.toImageResponseList(any())).thenReturn(List.of());

        List<CommentDTO.Response> result = commentService.listComments(1L, null);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getId()).isEqualTo(1L);
        assertThat(result.get(0).getReplies()).extracting(CommentDTO.Response::getId).containsExactly(2L, 4L);
        assertThat(result.get(0).getReplies().get(0).getReplyTo().getId()).isEqualTo(1L);
        assertThat(result.get(0).getReplies().get(0).getReplyTo().isDeleted()).isFalse();
        assertThat(result.get(0).getReplies().get(1).getReplyTo().getId()).isNull();
        assertThat(result.get(0).getReplies().get(1).getReplyTo().isDeleted()).isTrue();
        assertThat(result.get(1).getId()).isEqualTo(3L);
        assertThat(result.get(1).getReplies()).isEmpty();
    }

    @Test
    void deleteComment_deletesChildRepliesAndTheirImages() {
        Comment root = Comment.builder().issue(issue).author(userA).content("Root").build();
        root.setId(101L);
        Comment child = Comment.builder().issue(issue).author(userB).parent(root).replyToComment(root).content("Child").build();
        child.setId(102L);

        when(commentRepository.findById(101L)).thenReturn(Optional.of(root));
        when(commentRepository.findByReplyToCommentId(101L)).thenReturn(List.of(child));
        when(commentRepository.findByParentIdOrderByCreatedAtAsc(101L)).thenReturn(List.of(child));

        commentService.deleteComment(101L, 10L);

        assertThat(child.getReplyToComment()).isNull();
        verify(imageStorageService).deleteAllByEntity(ImageEntityType.COMMENT, 102L);
        verify(commentRepository).deleteAll(List.of(child));
        verify(imageStorageService).deleteAllByEntity(ImageEntityType.COMMENT, 101L);
        verify(commentRepository).delete(root);
    }

    private CommentDTO.Response mapResponse(Comment c) {
        return CommentDTO.Response.builder()
                .id(c.getId())
                .parentId(c.getParent() != null ? c.getParent().getId() : null)
                .content(c.getContent())
                .author(c.getAuthor() != null ? UserDTO.SummaryResponse.builder()
                        .id(c.getAuthor().getId())
                        .fullName(c.getAuthor().getFullName())
                        .build() : null)
                .replyToUser(c.getReplyToUser() != null ? UserDTO.SummaryResponse.builder()
                        .id(c.getReplyToUser().getId())
                        .fullName(c.getReplyToUser().getFullName())
                        .build() : null)
                .build();
    }
}
