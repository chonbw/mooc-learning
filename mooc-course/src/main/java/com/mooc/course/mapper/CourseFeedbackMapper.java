package com.mooc.course.mapper;

import com.mooc.course.domain.vo.CourseFeedbackViews.*;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface CourseFeedbackMapper {
    String VISIBLE = "c.deleted = 0 AND c.status IN (2, 4)";
    String FAVORITES = " FROM course_favorite f JOIN course c ON c.id = f.course_id WHERE f.user_id = #{userId} AND " + VISIBLE;
    @Select("SELECT COUNT(*) FROM course c WHERE c.id = #{courseId} AND " + VISIBLE)
    long publicCourse(@Param("courseId") long courseId);

    @Select("SELECT COUNT(*) FROM course_favorite WHERE user_id = #{userId} AND course_id = #{courseId}")
    long hasFavorite(@Param("userId") long userId, @Param("courseId") long courseId);

    @Insert("INSERT INTO course_favorite(user_id, course_id) VALUES(#{userId}, #{courseId})")
    void addFavorite(@Param("userId") long userId, @Param("courseId") long courseId);

    @Delete("DELETE FROM course_favorite WHERE user_id = #{userId} AND course_id = #{courseId}")
    void removeFavorite(@Param("userId") long userId, @Param("courseId") long courseId);

    @Select("SELECT COUNT(*)" + FAVORITES)
    long favoriteTotal(@Param("userId") long userId);

    @Select("SELECT CAST(c.id AS CHAR) AS courseId, c.name, c.cover_url AS coverUrl, c.price" + FAVORITES
            + " ORDER BY f.create_time DESC, f.course_id DESC LIMIT #{limit} OFFSET #{offset}")
    List<FavoriteRow> favoriteRows(@Param("userId") long userId, @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM course_review WHERE user_id = #{userId} AND course_id = #{courseId}")
    long hasReview(@Param("userId") long userId, @Param("courseId") long courseId);

    @Insert("INSERT INTO course_review(user_id, course_id, score, content) VALUES(#{userId}, #{courseId}, #{score}, #{content})")
    void addReview(@Param("userId") long userId, @Param("courseId") long courseId,
                   @Param("score") int score, @Param("content") String content);

    @Select("SELECT COUNT(*) AS total, ROUND(AVG(score), 2) AS averageScore FROM course_review WHERE course_id = #{courseId}")
    ReviewAggregate reviewAggregate(@Param("courseId") long courseId);

    @Select("SELECT score, content, create_time AS createTime FROM course_review WHERE course_id = #{courseId}"
            + " ORDER BY create_time DESC, user_id DESC LIMIT #{limit} OFFSET #{offset}")
    List<ReviewRow> reviewRows(@Param("courseId") long courseId, @Param("limit") int limit, @Param("offset") long offset);
}
