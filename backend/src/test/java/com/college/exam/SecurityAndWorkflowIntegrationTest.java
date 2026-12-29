package com.college.exam;

import com.college.exam.dto.UploadConfirmRequest;
import com.college.exam.dto.UploadPreviewResponse;
import com.college.exam.model.AdminUser;
import com.college.exam.model.ExamRecord;
import com.college.exam.model.Role;
import com.college.exam.model.UploadHistory;
import com.college.exam.repository.AdminUserRepository;
import com.college.exam.repository.ExamRecordRepository;
import com.college.exam.repository.UploadHistoryRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@EnableAutoConfiguration(exclude = {
        MongoAutoConfiguration.class,
        MongoDataAutoConfiguration.class,
        MongoRepositoriesAutoConfiguration.class
})
@TestPropertySource(properties = {
        "spring.data.mongodb.auto-index-creation=false",
        "app.admin.initial-password=",
        "app.upload.pdf-only=true",
        "app.upload.storage-dir=${java.io.tmpdir}/sesf-it-uploads",
        "app.rate-limit.student-per-minute=100",
        "app.rate-limit.login-per-minute=50"
})
class SecurityAndWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private AdminUserRepository adminUserRepository;

    @MockitoBean
    private ExamRecordRepository examRecordRepository;

    @MockitoBean
    private UploadHistoryRepository uploadHistoryRepository;

    @MockitoBean
    private MongoTemplate mongoTemplate;

    private List<ExamRecord> inMemoryRecords;
    private List<UploadHistory> inMemoryHistory;

    @BeforeEach
    void setUp() {
        inMemoryRecords = new CopyOnWriteArrayList<>();
        inMemoryHistory = new CopyOnWriteArrayList<>();

        AdminUser admin = new AdminUser("admin@college.in", passwordEncoder.encode("TestPass!234"), Role.ADMIN, true);
        admin.setId("admin-1");
        when(adminUserRepository.findByEmailIgnoreCase("admin@college.in")).thenReturn(Optional.of(admin));
        when(adminUserRepository.existsByEmailIgnoreCase("admin@college.in")).thenReturn(true);

        when(examRecordRepository.count()).thenAnswer(inv -> (long) inMemoryRecords.size());
        when(examRecordRepository.save(any(ExamRecord.class))).thenAnswer(inv -> {
            ExamRecord rec = inv.getArgument(0);
            if (rec.getId() == null) rec.setId("rec-" + (inMemoryRecords.size() + 1));
            inMemoryRecords.removeIf(r -> r.getId().equals(rec.getId()));
            inMemoryRecords.add(rec);
            return rec;
        });
        when(examRecordRepository.findByRegisterNoNormalizedOrderByExamDateAscStartTimeAsc(anyString()))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    return inMemoryRecords.stream().filter(r -> reg.equals(r.getRegisterNoNormalized())).toList();
                });
        when(examRecordRepository.findByRegisterNoNormalizedAndExamNameNormalizedAndExamDate(anyString(), anyString(), any(LocalDate.class)))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    String exam = inv.getArgument(1);
                    LocalDate date = inv.getArgument(2);
                    return inMemoryRecords.stream()
                            .filter(r -> reg.equals(r.getRegisterNoNormalized())
                                    && exam.equals(r.getExamNameNormalized())
                                    && date.equals(r.getExamDate()))
                            .findFirst();
                });
        when(examRecordRepository.findByRegisterNoNormalizedAndExamNameNormalizedAndExamDateAndSubjectCodeNormalized(
                anyString(), anyString(), any(LocalDate.class), anyString()))
                .thenAnswer(inv -> {
                    String reg = inv.getArgument(0);
                    String exam = inv.getArgument(1);
                    LocalDate date = inv.getArgument(2);
                    String code = inv.getArgument(3);
                    return inMemoryRecords.stream()
                            .filter(r -> reg.equals(r.getRegisterNoNormalized())
                                    && exam.equals(r.getExamNameNormalized())
                                    && date.equals(r.getExamDate())
                                    && code.equals(r.getSubjectCodeNormalized()))
                            .toList();
                });

        when(uploadHistoryRepository.save(any(UploadHistory.class))).thenAnswer(inv -> {
            UploadHistory h = inv.getArgument(0);
            inMemoryHistory.removeIf(x -> x.getId().equals(h.getId()));
            inMemoryHistory.add(h);
            return h;
        });
        when(uploadHistoryRepository.findById(anyString())).thenAnswer(inv -> {
            String id = inv.getArgument(0);
            return inMemoryHistory.stream().filter(h -> id.equals(h.getId())).findFirst();
        });
        when(uploadHistoryRepository.findAll()).thenAnswer(inv -> new ArrayList<>(inMemoryHistory));
        when(uploadHistoryRepository.countByDeletedFalse()).thenAnswer(inv -> inMemoryHistory.stream().filter(h -> !h.isDeleted()).count());
        when(uploadHistoryRepository.countByStatusIn(any())).thenAnswer(inv -> (long) inMemoryHistory.size());
        when(uploadHistoryRepository.findTop5ByOrderByUploadTimestampDesc()).thenAnswer(inv -> new ArrayList<>(inMemoryHistory));
        when(mongoTemplate.findDistinct(any(Query.class), eq("registerNoNormalized"), eq(ExamRecord.class), eq(String.class)))
                .thenAnswer(inv -> inMemoryRecords.stream().map(ExamRecord::getRegisterNoNormalized).distinct().toList());
        when(mongoTemplate.findDistinct(any(Query.class), eq("examNameNormalized"), eq(ExamRecord.class), eq(String.class)))
                .thenAnswer(inv -> inMemoryRecords.stream().map(ExamRecord::getExamNameNormalized).distinct().toList());
        when(mongoTemplate.findDistinct(any(Query.class), eq("hallNumber"), eq(ExamRecord.class), eq(String.class)))
                .thenAnswer(inv -> inMemoryRecords.stream().map(ExamRecord::getHallNumber).distinct().toList());
        when(mongoTemplate.findDistinct(any(Query.class), eq("block"), eq(ExamRecord.class), eq(String.class)))
                .thenAnswer(inv -> inMemoryRecords.stream().map(ExamRecord::getBlock).distinct().toList());
    }

    @Test
    void unauthorizedAndPublicRoutingWorkProperly() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        mockMvc.perform(get("/student")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/login")).andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/dashboard/statistics"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Access denied. Please log in as an administrator."));

        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin-login.html?unauthorized=true"));

        mockMvc.perform(get("/does-not-exist-page").accept(MediaType.TEXT_HTML))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsWrongAdminPassword() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@college.in",
                                "password", "WrongPassword!"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password."));
    }

    @Test
    void completePdfWorkflowFromUploadToStudentSearchAndPdfAccess() throws Exception {
        // 1. Admin login
        MvcResult loginResult = mockMvc.perform(post("/api/admin/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@college.in",
                                "password", "TestPass!234"
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertNotNull(session);

        // 2. Upload real PDF
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 8.5f);
                cs.setLeading(14f);
                cs.newLineAtOffset(20, 760);
                cs.showText("Student Name | Register No | Exam Name | Subject Name | Subject Code | Exam Date | Session | Start Time | End Time | Hall | Floor | Block | Seat No");
                cs.newLine();
                cs.showText("Arun Kumar | 00IT001 | Semester Exam | Java Programming | IT3501 | 2027-01-15 | FN | 10:00 AM | 01:00 PM | Hall 101 | First Floor | A Block | A101");
                cs.newLine();
                cs.endText();
            }
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        MockMultipartFile pdfFile = new MockMultipartFile("file", "seating.pdf", "application/pdf", pdfBytes);
        MvcResult previewRes = mockMvc.perform(multipart("/api/admin/upload/preview")
                        .file(pdfFile).session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(1))
                .andExpect(jsonPath("$.validRows").value(1))
                .andReturn();

        UploadPreviewResponse preview = objectMapper.readValue(
                previewRes.getResponse().getContentAsString(), UploadPreviewResponse.class
        );

        // 3. Revalidate endpoint works
        mockMvc.perform(post("/api/admin/upload/revalidate")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rows", preview.getRows()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validRows").value(1));

        // 4. Confirm import
        UploadConfirmRequest confirm = new UploadConfirmRequest();
        confirm.setPreviewToken(preview.getPreviewToken());
        confirm.setOriginalFileName(preview.getOriginalFileName());
        confirm.setFileType("PDF");
        confirm.setRows(preview.getRows());
        mockMvc.perform(post("/api/admin/upload/confirm")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(confirm)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted").value(1));

        // 5. Authorized admin can download original stored PDF
        mockMvc.perform(get("/api/admin/upload/" + preview.getUploadId() + "/pdf").session(session))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        // 6. Logout
        mockMvc.perform(post("/api/admin/logout").session(session).with(csrf()))
                .andExpect(status().isOk());

        // 7. Unauthenticated user CANNOT download private PDF
        mockMvc.perform(get("/api/admin/upload/" + preview.getUploadId() + "/pdf"))
                .andExpect(status().isUnauthorized());

        // 8. Student finds exact record preserving leading zeros (no _id exposed!)
        mockMvc.perform(get("/api/student/seat/00it001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exams[0].studentName").value("Arun Kumar"))
                .andExpect(jsonPath("$.exams[0].registerNo").value("00IT001"))
                .andExpect(jsonPath("$.exams[0].subjectCode").value("IT3501"))
                .andExpect(jsonPath("$.exams[0].examDay").value("Friday"))
                .andExpect(jsonPath("$.exams[0].session").value("FN"))
                .andExpect(jsonPath("$.exams[0].seatNumber").value("A101"))
                .andExpect(jsonPath("$.exams[0].id").doesNotExist());

        // 9. Not-found message matches exact specification
        mockMvc.perform(get("/api/student/seat/NO_SUCH_STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("No examination seating record found for this register number. Please check your register number or contact your examination office."));
    }
}
