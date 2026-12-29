package com.college.exam.dto;

import java.util.List;

public class StudentSearchResponse {
    private String registerNo;
    private boolean dataAvailable;
    private int count;
    private String message;
    private List<StudentExamResponse> exams;

    public StudentSearchResponse() {
    }

    public StudentSearchResponse(String registerNo, boolean dataAvailable, int count, String message, List<StudentExamResponse> exams) {
        this.registerNo = registerNo;
        this.dataAvailable = dataAvailable;
        this.count = count;
        this.message = message;
        this.exams = exams;
    }

    public String getRegisterNo() {
        return registerNo;
    }

    public boolean isDataAvailable() {
        return dataAvailable;
    }

    public int getCount() {
        return count;
    }

    public String getMessage() {
        return message;
    }

    public List<StudentExamResponse> getExams() {
        return exams;
    }
}
