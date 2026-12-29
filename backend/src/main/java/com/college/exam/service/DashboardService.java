package com.college.exam.service;

import com.college.exam.dto.DashboardStatsResponse;
import com.college.exam.model.ExamRecord;
import com.college.exam.model.UploadHistory;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.repository.UploadHistoryRepository;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private final ExamRecordRepository examRecordRepository;
    private final UploadHistoryRepository uploadHistoryRepository;
    private final UploadHistoryService uploadHistoryService;
    private final MongoTemplate mongoTemplate;

    public DashboardService(ExamRecordRepository examRecordRepository,
                            UploadHistoryRepository uploadHistoryRepository,
                            UploadHistoryService uploadHistoryService,
                            MongoTemplate mongoTemplate) {
        this.examRecordRepository = examRecordRepository;
        this.uploadHistoryRepository = uploadHistoryRepository;
        this.uploadHistoryService = uploadHistoryService;
        this.mongoTemplate = mongoTemplate;
    }

    public DashboardStatsResponse getStatistics() {
        long totalRecords = examRecordRepository.count();

        long uniqueStudents = 0;
        long totalExams = 0;
        long totalHalls = 0;
        long totalBlocks = 0;
        List<Map<String, Object>> recordsByHall = Collections.emptyList();
        List<Map<String, Object>> recordsByBlock = Collections.emptyList();
        List<Map<String, Object>> recordsByExam = Collections.emptyList();

        if (totalRecords > 0) {
            uniqueStudents = mongoTemplate
                    .findDistinct(new Query(), "registerNoNormalized", ExamRecord.class, String.class)
                    .size();
            totalExams = mongoTemplate
                    .findDistinct(new Query(), "examNameNormalized", ExamRecord.class, String.class)
                    .size();
            totalHalls = mongoTemplate
                    .findDistinct(new Query(), "hallNumber", ExamRecord.class, String.class)
                    .stream()
                    .filter(s -> s != null && !s.isBlank())
                    .count();
            totalBlocks = mongoTemplate
                    .findDistinct(new Query(), "block", ExamRecord.class, String.class)
                    .stream()
                    .filter(s -> s != null && !s.isBlank())
                    .count();

            recordsByHall = aggregateCounts("hallNumber", 8);
            recordsByBlock = aggregateCounts("block", 8);
            recordsByExam = aggregateCounts("examName", 8);
        }

        long successfulUploads = uploadHistoryRepository.countByStatusIn(
                List.of(UploadHistory.Status.COMPLETED, UploadHistory.Status.COMPLETED_WITH_ERRORS, UploadHistory.Status.PARTIAL)
        );
        long totalUploadedFiles = uploadHistoryRepository.countByDeletedFalse();
        long totalImportedRecords = 0;
        long totalFailedRecords = 0;
        for (UploadHistory h : uploadHistoryRepository.findAll()) {
            if (!h.isDeleted()) {
                totalImportedRecords += h.getSuccessfulRecords() + h.getUpdatedRecords();
                totalFailedRecords += h.getFailedRecords();
            }
        }

        DashboardStatsResponse stats = new DashboardStatsResponse();
        stats.setTotalRecords(totalRecords);
        stats.setTotalUniqueStudents(uniqueStudents);
        stats.setTotalExaminations(totalExams);
        stats.setTotalSuccessfulUploads(successfulUploads);
        stats.setTotalUploadedFiles(totalUploadedFiles);
        stats.setTotalImportedRecords(totalImportedRecords);
        stats.setTotalFailedRecords(totalFailedRecords);
        stats.setTotalHalls(totalHalls);
        stats.setTotalBlocks(totalBlocks);
        stats.setRecordsByHall(recordsByHall);
        stats.setRecordsByBlock(recordsByBlock);
        stats.setRecordsByExam(recordsByExam);
        stats.setRecentUploads(uploadHistoryService.getRecentUploads());
        return stats;
    }

    private List<Map<String, Object>> aggregateCounts(String fieldName, int limit) {
        try {
            Aggregation agg = Aggregation.newAggregation(
                    Aggregation.match(Criteria.where(fieldName).ne(null).ne("")),
                    Aggregation.group(fieldName).count().as("count"),
                    Aggregation.sort(Sort.Direction.DESC, "count"),
                    Aggregation.limit(limit)
            );
            AggregationResults<Document> results = mongoTemplate.aggregate(agg, ExamRecord.class, Document.class);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Document doc : results.getMappedResults()) {
                Object labelObj = doc.get("_id");
                Object countObj = doc.get("count");
                if (labelObj != null && countObj instanceof Number n) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("label", labelObj.toString());
                    item.put("count", n.longValue());
                    out.add(item);
                }
            }
            return out;
        } catch (RuntimeException ex) {
            return Collections.emptyList();
        }
    }
}
