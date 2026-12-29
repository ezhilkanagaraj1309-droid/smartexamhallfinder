package com.college.exam.dto;

import java.util.ArrayList;
import java.util.List;

public class UploadPreviewRowDto {
    public enum ValidationStatus {
        VALID,
        INVALID,
        WARNING,
        DUPLICATE_IN_DB,
        DUPLICATE_IN_FILE
    }

    public enum DuplicateAction {
        SKIP,
        UPDATE
    }

    private int rowNumber;
    private String registerNo;
    private String studentName;
    private String examName;
    private String subjectName;
    private String subjectCode;
    private String examDate;
    private String examDay;
    private String session;
    private String startTime;
    private String endTime;
    private String hallNumber;
    private String block;
    private String floor;
    private String seatNumber;
    private String seatingRowNumber;
    private ValidationStatus status;
    private DuplicateAction duplicateAction = DuplicateAction.SKIP;
    private String existingRecordId;
    private Double ocrConfidence;
    private boolean included = true;
    private List<String> messages = new ArrayList<>();

    public int getRowNumber() {
        return rowNumber;
    }

    public void setRowNumber(int rowNumber) {
        this.rowNumber = rowNumber;
    }

    public String getRegisterNo() {
        return registerNo;
    }

    public void setRegisterNo(String registerNo) {
        this.registerNo = registerNo;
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

    public String getSession() {
        return session;
    }

    public void setSession(String session) {
        this.session = session;
    }

    public String getExamDate() {
        return examDate;
    }

    public void setExamDate(String examDate) {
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

    public String getSeatingRowNumber() {
        return seatingRowNumber;
    }

    public void setSeatingRowNumber(String seatingRowNumber) {
        this.seatingRowNumber = seatingRowNumber;
    }

    public ValidationStatus getStatus() {
        return status;
    }

    public void setStatus(ValidationStatus status) {
        this.status = status;
    }

    public DuplicateAction getDuplicateAction() {
        return duplicateAction;
    }

    public void setDuplicateAction(DuplicateAction duplicateAction) {
        this.duplicateAction = duplicateAction;
    }

    public String getExistingRecordId() {
        return existingRecordId;
    }

    public void setExistingRecordId(String existingRecordId) {
        this.existingRecordId = existingRecordId;
    }

    public Double getOcrConfidence() {
        return ocrConfidence;
    }

    public void setOcrConfidence(Double ocrConfidence) {
        this.ocrConfidence = ocrConfidence;
    }

    public boolean isIncluded() {
        return included;
    }

    public void setIncluded(boolean included) {
        this.included = included;
    }

    public List<String> getMessages() {
        return messages;
    }

    public void setMessages(List<String> messages) {
        this.messages = messages != null ? messages : new ArrayList<>();
    }
}
