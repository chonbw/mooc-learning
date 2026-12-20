package com.mooc.course.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CourseFeedbackViews {
    private CourseFeedbackViews() {}
    @Data @AllArgsConstructor public static class FavoriteStatus { private boolean favorite; }
    @Data @AllArgsConstructor public static class ReviewStatus { private boolean reviewed; private boolean eligible; }
    @Data @AllArgsConstructor public static class FavoritePage { private long total; private long pages; private List<FavoriteRow> list; }
    @Data @AllArgsConstructor public static class ReviewPage { private long total; private long pages; private BigDecimal averageScore; private List<ReviewRow> list; }
    @Data @NoArgsConstructor public static class FavoriteRow { private String courseId; private String name; private String coverUrl; private Integer price; }
    @Data @NoArgsConstructor public static class ReviewRow { private Integer score; private String content; private LocalDateTime createTime; }
    @Data @NoArgsConstructor public static class ReviewAggregate { private long total; private BigDecimal averageScore; }
}
