package com.college.exam.repository;

import com.college.exam.model.ExamRecord;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExamRecordRepository extends MongoRepository<ExamRecord, String> {

    List<ExamRecord> findByRegisterNoNormalizedOrderByExamDateAscStartTimeAsc(String registerNoNormalized);

    Optional<ExamRecord> findByRegisterNoNormalizedAndExamNameNormalizedAndExamDate(
            String registerNoNormalized,
            String examNameNormalized,
            LocalDate examDate
    );

    List<ExamRecord> findByRegisterNoNormalizedAndExamNameNormalizedAndExamDateAndSubjectCodeNormalized(
            String registerNoNormalized,
            String examNameNormalized,
            LocalDate examDate,
            String subjectCodeNormalized
    );

    List<ExamRecord> findByUploadBatchId(String uploadBatchId);

    long countByUploadBatchId(String uploadBatchId);

    long deleteByUploadBatchId(String uploadBatchId);
}
