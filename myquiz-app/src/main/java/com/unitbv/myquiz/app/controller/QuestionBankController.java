package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionBankExportDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterRequestDto;
import com.unitbv.myquiz.api.dto.QuestionBankFilterResponseDto;
import com.unitbv.myquiz.api.dto.QuestionBankStatisticsDto;
import com.unitbv.myquiz.api.dto.QuestionBankSummaryDto;
import com.unitbv.myquiz.api.dto.QuestionBankUpsertDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.interfaces.QuestionBankApi;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.entities.Question;
import com.unitbv.myquiz.app.services.files.ExportService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/question-banks"})
@CrossOrigin(origins = "${FRONTEND_URL}")
public class QuestionBankController implements QuestionBankApi {

    private static final Logger log = LoggerFactory.getLogger(QuestionBankController.class);
    private static final String REGEX_SAFE = "[^a-zA-Z0-9]";
    private static final String DEFAULT_COURSE = "course";
    private static final String DEFAULT_QUESTIONBANK = "questionBank";
    private final QuestionBankService questionBankService;
    private final QuestionErrorService questionErrorService;
    private final ExportService exportService;

    // Remove @Autowired for constructor injection (Spring 4.3+ does this automatically)
    public QuestionBankController(QuestionBankService questionBankService, QuestionErrorService questionErrorService, ExportService exportService) {
        this.questionBankService = questionBankService;
        this.questionErrorService = questionErrorService;
        this.exportService = exportService;
    }

    @Override
    public ResponseEntity<List<QuestionBankDto>> getAllQuestionBanks() {
        log.atInfo().log("QuestionBankController.getAllQuestionBanks called");
        List<QuestionBankDto> questionBanks = questionBankService.getAllQuestionBanks();
        log.atInfo().addArgument(questionBanks.size()).log("Retrieved {} question banks");
        return ResponseEntity.ok(questionBanks);
    }

    /**
     * Get QuestionBank by ID
     */
    @Override
    public ResponseEntity<QuestionBankDto> getQuestionBankById(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        QuestionBankDto questionBank = questionBankService.getQuestionBankById(id);
        log.atInfo().addArgument(questionBank.getName()).log("Retrieved question bank: {}");
        return ResponseEntity.ok(questionBank);
    }

    @Override
    public ResponseEntity<QuestionBankExportDto> getQuestionBankExtendedById(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        return ResponseEntity.ok(questionBankService.getQuestionBankExtendedById(id));
    }

    /**
     * Create new QuestionBank
     */
    @Override
    public ResponseEntity<QuestionBankDto> createQuestionBank(@Valid @RequestBody QuestionBankUpsertDto questionBankDto) {
        if (questionBankDto == null) {
            throw new InvalidRequestException("Question bank payload cannot be null");
        }
        var questionBank = questionBankService.createQuestionBank(questionBankDto.getCourse(), questionBankDto.getName(), questionBankDto.getStudyYear());
        if (questionBank == null || questionBank.getId() == null) {
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Question bank creation returned no persisted entity");
        }
        QuestionBankDto createdDto = questionBankService.getQuestionBankBasicById(questionBank.getId());
        if (createdDto == null) {
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Created question bank could not be read back");
        }
        return ResponseEntity.status(201).body(createdDto);
    }

    /**
     * Update QuestionBank by ID
     */
    @Override
    public ResponseEntity<QuestionBankDto> updateQuestionBank(@PathVariable(ControllerSettings.PATH_ID) Long id, @Valid @RequestBody QuestionBankUpsertDto questionBankDto) {
        if (questionBankDto == null) {
            throw new InvalidRequestException("Question bank payload cannot be null");
        }
        var updatedQuestionBank = questionBankService.updateQuestionBank(id, questionBankDto.getCourse(), questionBankDto.getName(), questionBankDto.getStudyYear());
        if (updatedQuestionBank == null) {
            throw new ResourceNotFoundException(ApiErrorCode.QUESTION_BANK_NOT_FOUND, "QuestionBank not found with ID: " + id);
        }
        QuestionBankDto updatedDto = questionBankService.getQuestionBankBasicById(updatedQuestionBank.getId());
        if (updatedDto == null) {
            throw new ApiException(ApiErrorCode.INTERNAL_ERROR, "Updated question bank could not be read back");
        }
        return ResponseEntity.ok(updatedDto);
    }

    /**
     * Delete QuestionBank by ID
     */
    @Override
    public ResponseEntity<Void> deleteQuestionBank(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        log.atInfo().addArgument(id).log("QuestionBankController.deleteQuestionBank called for question bank ID: {}");
        questionBankService.deleteQuestionBankById(id);
        log.atInfo().addArgument(id).log("Successfully deleted question bank with ID: {}");
        return ResponseEntity.noContent().build();
    }

    /**
     * Get QuestionBanks by Course ID
     */
    @Override
    public ResponseEntity<List<QuestionBankDto>> getQuestionBanksByCourseId(@PathVariable(ControllerSettings.PATH_COURSE_ID) Long courseId) {
        return ResponseEntity.ok(questionBankService.getQuestionBanksByCourseId(courseId));
    }

    @Override
    public ResponseEntity<List<QuestionBankDto>> getQuestionBanksByCourseName(@PathVariable(ControllerSettings.PATH_COURSE_NAME) String courseName) {
        if (courseName == null || courseName.isBlank()) {
            throw new InvalidRequestException("Course name cannot be blank");
        }
        return ResponseEntity.ok(questionBankService.getQuestionBanksByCourse(courseName));
    }

    private String buildCsvLineMC(int number, QuestionDto dto, String chapter, String title, String questionText) {
        String[] weights = new String[4];
        String[] responses = new String[4];
        weights[0] = dto.getWeightResponse1() != null ? dto.getWeightResponse1().toString() : "";
        weights[1] = dto.getWeightResponse2() != null ? dto.getWeightResponse2().toString() : "";
        weights[2] = dto.getWeightResponse3() != null ? dto.getWeightResponse3().toString() : "";
        weights[3] = dto.getWeightResponse4() != null ? dto.getWeightResponse4().toString() : "";
        responses[0] = dto.getResponse1() != null ? dto.getResponse1() : "";
        responses[1] = dto.getResponse2() != null ? dto.getResponse2() : "";
        responses[2] = dto.getResponse3() != null ? dto.getResponse3() : "";
        responses[3] = dto.getResponse4() != null ? dto.getResponse4() : "";
        StringBuilder line = new StringBuilder();
        line.append(number).append(",");
        line.append(chapter).append(",");
        line.append(title).append(",");
        line.append("\"").append(questionText.replace("\"", "\"\"")).append("\"").append(",");
        for (int i = 0; i < 4; i++) {
            line.append(weights[i]).append(",");
            line.append("\"").append(responses[i].replace("\"", "\"\"")).append("\"");
            if (i < 3) line.append(",");
        }
        line.append("\n");
        return line.toString();
    }

    private String buildCsvLineTF(int number, QuestionDto dto, String chapter, String title, String questionText) {
        String weightTrue = dto.getWeightTrue() != null ? dto.getWeightTrue().toString() : "";
        String weightFalse = dto.getWeightFalse() != null ? dto.getWeightFalse().toString() : "";
        return number + "," + chapter + "," + title + "," + "\"" + questionText.replace("\"", "\"\"") + "\"" + "," + weightTrue + "," + weightFalse + "\n";
    }

    @Override
    public ResponseEntity<byte[]> exportQuestionBankToCsv(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        QuestionBankDto questionBank = questionBankService.getQuestionBankById(id);
        List<?> questionsRaw = questionBankService.getQuestionsByQuestionBankId(id);
        String safeCourse = questionBank.getCourse() != null ? questionBank.getCourse().replaceAll(REGEX_SAFE, "_") : DEFAULT_COURSE;
        String safeQuestionBankName = questionBank.getName() != null ? questionBank.getName().replaceAll(REGEX_SAFE, "_") : DEFAULT_QUESTIONBANK;
        String safeYear = questionBank.getStudyYear() != null ? questionBank.getStudyYear().getValue() : "year";
        String filename = String.format("%s_%s_%s_MC.csv", safeCourse, safeQuestionBankName, safeYear);
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Nr.,Curs,Titlu intrebare,Text intrebare,PR1,Raspuns 1,PR2,Raspuns 2,PR3,Raspuns 3,PR4,Raspuns 4, Feedback\n");
        int number = 1;
        for (Object q : questionsRaw) {
            Question question = (Question) q;
            if (question.getType() == null || !question.getType().equals(QuestionType.MULTICHOICE)) continue;
            QuestionDto dto = toDto(question);
            String chapter = dto.getChapter() != null ? dto.getChapter() : "";
            String title = questionBank.getName();
            String questionText = dto.getText() != null ? dto.getText() : "";
            csv.append(buildCsvLineMC(number++, dto, chapter, title, questionText));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename)
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public ResponseEntity<byte[]> exportQuestionBankToCsvTF(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        QuestionBankDto questionBank = questionBankService.getQuestionBankById(id);
        List<?> questionsRaw = questionBankService.getQuestionsByQuestionBankId(id);
        String safeCourse = questionBank.getCourse() != null ? questionBank.getCourse().replaceAll(REGEX_SAFE, "_") : DEFAULT_COURSE;
        String safeQuestionBankName = questionBank.getName() != null ? questionBank.getName().replaceAll(REGEX_SAFE, "_") : DEFAULT_QUESTIONBANK;
        String safeYear = questionBank.getStudyYear() != null ? questionBank.getStudyYear().getValue() : "year";
        String filename = String.format("%s_%s_%s_TF.csv", safeCourse, safeQuestionBankName, safeYear);
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Nr.,Curs,Titlu,Text intrebare (afirmatie),TRUE,FALSE,Feedback\n");
        int number = 1;
        for (Object q : questionsRaw) {
            Question question = (Question) q;
            if (question.getType() == null || !question.getType().equals(QuestionType.TRUEFALSE)) continue;
            QuestionDto dto = toDto(question);
            String chapter = dto.getChapter() != null ? dto.getChapter() : "";
            String title = dto.getTitle();
            String questionText = dto.getText() != null ? dto.getText() : "";
            csv.append(buildCsvLineTF(number++, dto, chapter, title, questionText));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename)
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public ResponseEntity<byte[]> exportQuestionBankToXml(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        if (!hasExportXmlPermission()) {
            throw new ApiException(ApiErrorCode.ACCESS_DENIED, "EXPORT_XML permission required");
        }

        QuestionBankDto questionBank = questionBankService.getQuestionBankById(id);
        String category = (questionBank.getCourse() != null ? questionBank.getCourse() : DEFAULT_COURSE) + "-" + (questionBank.getName() != null ? questionBank.getName() : DEFAULT_QUESTIONBANK);
        String xml = exportService.generateQuestionBankXml(category, id);

        String safeCourse = questionBank.getCourse() != null ? questionBank.getCourse().replaceAll(REGEX_SAFE, "_") : DEFAULT_COURSE;
        String safeQuestionBankName = questionBank.getName() != null ? questionBank.getName().replaceAll(REGEX_SAFE, "_") : DEFAULT_QUESTIONBANK;
        String safeYear = questionBank.getStudyYear() != null ? questionBank.getStudyYear().getValue() : "year";
        String filename = String.format("%s_%s_%s.xml", safeCourse, safeQuestionBankName, safeYear);

        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML).header(HttpHeaders.CONTENT_DISPOSITION, ControllerSettings.HEADER_ATTACHMENT_FILENAME_PREFIX + filename).body(
                xml.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Get QuestionBank statistics
     */
    @Override
    public ResponseEntity<QuestionBankStatisticsDto> getQuestionBankStatistics(@PathVariable(ControllerSettings.PATH_ID) Long id) {
        QuestionBankDto questionBank = questionBankService.getQuestionBankById(id);
        List<Question> questions = questionBankService.getQuestionsByQuestionBankId(id);
        Map<Long, QuestionBankStatisticsDto.AuthorStatsDto> statsMap = new java.util.HashMap<>();
        for (Question q : questions) {
            if (q.getQuestionBankAuthor() == null) continue;
            Long authorId = q.getQuestionBankAuthor().getId();
            String authorName = q.getQuestionBankAuthor().getAuthorName();
            QuestionBankStatisticsDto.AuthorStatsDto stat = statsMap.getOrDefault(authorId, new QuestionBankStatisticsDto.AuthorStatsDto());
            stat.setAuthorId(authorId);
            stat.setAuthorName(authorName);
            if (q.getType() == QuestionType.MULTICHOICE) stat.setMcCount(stat.getMcCount() + 1);
            if (q.getType() == QuestionType.TRUEFALSE) stat.setTfCount(stat.getTfCount() + 1);
            statsMap.put(authorId, stat);
        }
        // Count errors per author
        for (QuestionBankStatisticsDto.AuthorStatsDto stat : statsMap.values()) {
            int errorCount = questionErrorService.countErrorsByAuthorAndQuestionBank(stat.getAuthorId(), questionBank.getId());
            stat.setErrorCount(errorCount);
        }
        QuestionBankStatisticsDto dto = new QuestionBankStatisticsDto();
        dto.setQuestionBank(QuestionBankSummaryDto.from(questionBank));
        dto.setAuthorStats(new java.util.ArrayList<>(statsMap.values()));
        return ResponseEntity.ok(dto);
    }

    /**
     * Filter questionBanks
     */
    @Override
    public ResponseEntity<QuestionBankFilterResponseDto> filterQuestionBanks(@Valid @RequestBody QuestionBankFilterRequestDto filterInput) {
        log.atInfo().addArgument(filterInput).log("QuestionBankController.filterQuestionBanks called with input: {}");
        QuestionBankFilterResponseDto result = questionBankService.filterQuestionBanks(filterInput);
        log.atInfo().addArgument(result.getQuestionBanks().size()).log("Filtered question banks count: {}");
        return ResponseEntity.ok(result);
    }

    private QuestionDto toDto(Question question) {
        QuestionDto dto = new QuestionDto();
        dto.setId(question.getId());
        dto.setTitle(question.getTitle());
        dto.setText(question.getText());
        dto.setResponse1(question.getResponse1());
        dto.setResponse2(question.getResponse2());
        dto.setResponse3(question.getResponse3());
        dto.setResponse4(question.getResponse4());
        dto.setWeightResponse1(question.getWeightResponse1());
        dto.setWeightResponse2(question.getWeightResponse2());
        dto.setWeightResponse3(question.getWeightResponse3());
        dto.setWeightResponse4(question.getWeightResponse4());
        dto.setWeightTrue(question.getWeightTrue());
        dto.setWeightFalse(question.getWeightFalse());
        dto.setChapter(question.getChapter());
        return dto;
    }

    private boolean hasExportXmlPermission() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream().anyMatch(authority -> ControllerSettings.PERMISSION_EXPORT_XML.equals(authority.getAuthority()));
    }
}


