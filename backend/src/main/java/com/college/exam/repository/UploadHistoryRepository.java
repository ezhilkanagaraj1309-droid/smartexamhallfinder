package com.college.exam.repository;

import com.college.exam.model.UploadHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface UploadHistoryRepository extends MongoRepository<UploadHistory, String> {

    Page<UploadHistory> findAllByOrderByUploadTimestampDesc(Pageable pageable);

    Page<UploadHistory> findByDeletedFalseOrderByUploadTimestampDesc(Pageable pageable);

    List<UploadHistory> findTop5ByOrderByUploadTimestampDesc();

    List<UploadHistory> findByStatusInAndDeletedFalseOrderByUploadTimestampDesc(List<UploadHistory.Status> statuses);

    long countByStatusIn(List<UploadHistory.Status> statuses);

    long countByDeletedFalse();

    long countByStoredFileName(String storedFileName);
}
