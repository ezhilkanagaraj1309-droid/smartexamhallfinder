package com.college.exam.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;

@Document(collection = "exam_records")
@CompoundIndexes({
        @CompoundIndex(
                name = "uk_register_exam_date",
                def = "{'registerNoNormalized': 1, 'examNameNormalized': 1, 'examDate': 1}",
                unique = true
        ),
        @CompoundIndex(
                name = "idx_exam_date_name",
                def = "{'examDate': 1, 'examNameNormalized': 1}"
        )
})
public class ExamRecord {

    @Id
    private String id;

    private String registerNo;

    @Indexed(name = "idx_register_no_norm")
    private String registerNoNormalized;

    private String studentName;

    private String examName;

    private String subjectName;

    private String subjectCode;

    @Indexed(name = "idx_subject_code_norm")
    private String subjectCodeNormalized;

    private String session;

    @Indexed(name = "idx_exam_name_norm")
    private String examNameNormalized;

    @Indexed(name = "idx_exam_date")
    private LocalDate examDate;

    private String examDay;

    private String startTime;

    private String endTime;

    private String hallNumber;

    private String block;

    private String floor;

    private String seatNumber;

    private String rowNumber;

    @Indexed(name = "idx_upload_batch")
    private String uploadBatchId;

    private Instant createdAt;

    private Instant updatedAt;

    private String createdBy;

    private String updatedBy;

    public ExamRecord() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getRegisterNo() {
        return registerNo;
    }

    public void setRegisterNo(String registerNo) {
        this.registerNo = registerNo;
    }

    public String getRegisterNoNormalized() {
        return registerNoNormalized;
    }

    public void setRegisterNoNormalized(String registerNoNormalized) {
        this.registerNoNormalized = registerNoNormalized;
    }

    public String getStudentName() {
        return studentName;
    }

    public void setStudentName(String studentName) {
        this.studentName = studentName;
    }

    public String getExamName() {
        return examName;
    }

    public void setExamName(String examName) {
        this.examName = examName;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public String getSubjectCodeNormalized() {
        return subjectCodeNormalized;
    }

    public void setSubjectCodeNormalized(String subjectCodeNormalized) {
        this.subjectCodeNormalized = subjectCodeNormalized;
    }

    public String getSession() {
        return session;
    }

    public void setSession(String session) {
        this.session = session;
    }

    public String getExamNameNormalized() {
        return examNameNormalized;
    }

    public void setExamNameNormalized(String examNameNormalized) {
        this.examNameNormalized = examNameNormalized;
    }

    public LocalDate getExamDate() {
        return examDate;
    }

    public void setExamDate(LocalDate examDate) {
        this.examDate = examDate;
    }

    public String getExamDay() {
        return examDay;
    }

    public void setExamDay(String examDay) {
        this.examDay = examDay;
    }

    public String getStartTime() {
        return startTime;
    }

    public void setStartTime(String startTime) {
        this.startTime = startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public String getHallNumber() {
        return hallNumber;
    }

    public void setHallNumber(String hallNumber) {
        this.hallNumber = hallNumber;
    }

    public String getBlock() {
        return block;
    }

    public void setBlock(String block) {
        this.block = block;
    }

    public String getFloor() {
        return floor;
    }

    public void setFloor(String floor) {
        this.floor = floor;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
    }

    public String getRowNumber() {
        return rowNumber;
    }

    public void setRowNumber(String rowNumber) {
        this.rowNumber = rowNumber;
    }

    public String getUploadBatchId() {
        return uploadBatchId;
    }

    public void setUploadBatchId(String uploadBatchId) {
        this.uploadBatchId = uploadBatchId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }
}
