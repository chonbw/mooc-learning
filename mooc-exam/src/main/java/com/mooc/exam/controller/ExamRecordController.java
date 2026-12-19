package com.mooc.exam.controller;

import com.mooc.api.client.course.CatalogueClient;
import com.mooc.api.client.course.CourseClient;
import com.mooc.api.dto.course.CataSimpleInfoDTO;
import com.mooc.api.dto.course.CourseSimpleInfoDTO;
import com.mooc.api.dto.exam.QuestionDTO;
import com.mooc.common.domain.dto.PageDTO;
import com.mooc.common.exceptions.BadRequestException;
import com.mooc.common.utils.UserContext;
import com.mooc.exam.service.IQuestionService;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.mongodb.client.model.Filters.*;
import static com.mongodb.client.model.Projections.include;
import static com.mongodb.client.model.Sorts.descending;

@RestController
@RequestMapping("/exams")
public class ExamRecordController {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Shanghai"));
    private final MongoCollection<Document> records;
    private final CourseClient courses;
    private final CatalogueClient catalogues;
    private final IQuestionService questions;

    public ExamRecordController(MongoClient mongo, CourseClient courses, CatalogueClient catalogues,
                                IQuestionService questions) {
        this.records = mongo.getDatabase("exam").getCollection("exam_record");
        this.courses = courses;
        this.catalogues = catalogues;
        this.questions = questions;
    }

    private Bson submittedByMe() {
        Long user = UserContext.getUser();
        if (user == null || user <= 0) {
            throw new BadRequestException("请先登录");
        }
        return and(eq("userId", user), ne("commitTime", null));
    }

    @GetMapping("/page")
    public PageDTO<Map<String, Object>> page(@RequestParam(defaultValue = "1") int pageNo,
                                             @RequestParam(defaultValue = "10") int pageSize) {
        long offset = (pageNo - 1L) * pageSize;
        if (pageNo < 1 || pageSize < 1 || pageSize > 100 || offset > Integer.MAX_VALUE) {
            throw new BadRequestException("分页参数错误");
        }
        Bson filter = submittedByMe();
        long total = records.countDocuments(filter);
        long pages = (total + pageSize - 1) / pageSize;
        if (offset >= total) return PageDTO.empty(total, pages);
        List<Document> docs = records.find(filter)
                .projection(include("courseId", "sectionId", "type", "score", "beginTime", "commitTime"))
                .sort(descending("commitTime", "_id")).skip((int) offset).limit(pageSize).into(new ArrayList<>());
        Set<Long> courseIds = new HashSet<>(), sectionIds = new HashSet<>();
        for (Document doc : docs) {
            courseIds.add(doc.getLong("courseId"));
            sectionIds.add(doc.getLong("sectionId"));
        }
        Map<Long, String> names = courses.getSimpleInfoList(courseIds).stream()
                .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, CourseSimpleInfoDTO::getName));
        Map<Long, String> sections = catalogues.batchQueryCatalogue(sectionIds).stream()
                .collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Document doc : docs) {
            Date start = doc.getDate("beginTime"), end = doc.getDate("commitTime");
            Map<String, Object> row = new HashMap<>();
            // Send long IDs as strings to preserve precision in the browser.
            row.put("id", doc.get("_id").toString());
            row.put("courseName", names.getOrDefault(doc.getLong("courseId"), "课程已下架"));
            row.put("sectionName", sections.getOrDefault(doc.getLong("sectionId"), "小节已移除"));
            row.put("type", doc.get("type"));
            row.put("score", doc.get("score"));
            row.put("commitTime", TIME.format(end.toInstant()));
            row.put("duration", start == null ? 0 : Math.max(0, Duration.between(start.toInstant(), end.toInstant()).getSeconds()));
            rows.add(row);
        }
        return new PageDTO<>(total, pages, rows);
    }

    @GetMapping("/{id}")
    public List<Document> detail(@PathVariable("id") long id) {
        Document record = records.find(and(submittedByMe(), eq("_id", id)))
                .projection(include("details")).first();
        if (record == null) throw new BadRequestException("考试记录不存在");
        List<Document> details = record.getList("details", Document.class, Collections.emptyList());
        if (details.isEmpty()) return Collections.emptyList();
        List<Long> ids = details.stream().map(d -> d.getLong("questionId")).distinct().collect(Collectors.toList());
        Map<Long, QuestionDTO> byId = questions.queryQuestionByIds(ids).stream()
                .collect(Collectors.toMap(QuestionDTO::getId, Function.identity()));
        List<Document> result = new ArrayList<>();
        for (Document item : details) {
            QuestionDTO question = byId.get(item.getLong("questionId"));
            if (question == null) throw new BadRequestException("历史试题不存在");
            result.add(new Document("question", question).append("answer", item.get("answer"))
                    .append("correct", item.get("correct")).append("score", item.get("score")));
        }
        return result;
    }
}
