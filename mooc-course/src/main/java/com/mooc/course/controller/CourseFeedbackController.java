package com.mooc.course.controller;

import com.mooc.course.domain.dto.CourseReviewCreateDTO;
import com.mooc.course.domain.vo.CourseFeedbackViews.*;
import com.mooc.course.service.impl.CourseFeedbackService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import javax.validation.Valid;

@RestController
@RequestMapping("/courses")
@RequiredArgsConstructor
public class CourseFeedbackController {
    private final CourseFeedbackService feedback;

    @GetMapping("/{id}/favorite")
    public FavoriteStatus favoriteStatus(@PathVariable("id") long id) { return feedback.favoriteStatus(id); }

    @PutMapping("/{id}/favorite")
    public FavoriteStatus favorite(@PathVariable("id") long id) { return feedback.favorite(id); }

    @DeleteMapping("/{id}/favorite")
    public FavoriteStatus unfavorite(@PathVariable("id") long id) { return feedback.unfavorite(id); }

    @GetMapping("/favorites")
    public FavoritePage favorites(@RequestParam(name = "pageNo", defaultValue = "1") int pageNo,
                                  @RequestParam(name = "pageSize", defaultValue = "10") int pageSize) {
        return feedback.favorites(pageNo, pageSize);
    }

    @GetMapping("/{id}/reviews")
    public ReviewPage reviews(@PathVariable("id") long id,
                              @RequestParam(name = "pageNo", defaultValue = "1") int pageNo,
                              @RequestParam(name = "pageSize", defaultValue = "10") int pageSize) {
        return feedback.reviews(id, pageNo, pageSize);
    }

    @GetMapping("/{id}/reviews/mine")
    public ReviewStatus mine(@PathVariable("id") long id) { return feedback.myReview(id); }

    @PostMapping("/{id}/reviews")
    public ReviewStatus review(@PathVariable("id") long id, @Valid @RequestBody CourseReviewCreateDTO input) {
        return feedback.review(id, input);
    }
}
