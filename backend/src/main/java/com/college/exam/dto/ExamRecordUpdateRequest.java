package com.college.exam.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ExamRecordUpdateRequest {

    @NotBlank(message = "Registration number is required.")
    @Size(max = 40, message = "Registration number is too long.")
    private String registerNo;

    @Size(max = 120, message = "Student name is too long.")
    private String studentName;

    @NotBlank(message = "Examination name is required.")
    @Size(max = 160, message = "Examination name is too long.")
    private String examName;

    @Size(max = 160, message = "Subject name is too long.")
    private String subjectName;

    @Size(max = 40, message = "Subject code is too long.")
    private String subjectCode;

    @Size(max = 40, message = "Session is too long.")
    private String session;

    @NotBlank(message = "Examination date is required.")
    @Size(max = 40, message = "Examination date is too long.")
    private String examDate;

    @Size(max = 20, message = "Examination day is too long.")
    private String examDay;

    @Size(max = 30, message = "Start time is too long.")
    private String startTime;

    @Size(max = 30, message = "End time is too long.")
    private String endTime;

    @NotBlank(message = "Hall number is required.")
    @Size(max = 40, message = "Hall number is too long.")
    private String hallNumber;

    @Size(max = 60, message = "Block is too long.")
    private String block;

    @Size(max = 40, message = "Floor is too long.")
    private String floor;

    @NotBlank(message = "Seat number is required.")
    @Size(max = 40, message = "Seat number is too long.")
    private String seatNumber;

    @Size(max = 40, message = "Row number is too long.")
    private String rowNumber;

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

    public String getRowNumber() {
        return rowNumber;
    }

    public void setRowNumber(String rowNumber) {
        this.rowNumber = rowNumber;
    }
}
