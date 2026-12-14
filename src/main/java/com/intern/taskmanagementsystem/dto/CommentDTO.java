package com.intern.taskmanagementsystem.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public final class CommentDTO {

    private CommentDTO() {}

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        @NotBlank(message = "Nội dung bình luận không được để trống")
        private String content;

        /** ID bình luận được trả lời (nullable — hệ thống tự ép tối đa 2 cấp). */
        private Long parentId;

        public CreateRequest(String content) {
            this.content = content;
        }
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateRequest {
        @NotBlank(message = "Nội dung bình luận không được để trống")
        private String content;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReplyToPreview {
        private Long id;
        private String authorName;
        private String contentPreview;
        private boolean hasImages;
        private boolean deleted;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Response {
        private Long id;
        private Long parentId;
        private String content;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private UserDTO.SummaryResponse author;
        private UserDTO.SummaryResponse replyToUser;
        private ReplyToPreview replyTo;
        private List<ImageDTO.Response> images;
        private List<Response> replies;
    }
}
