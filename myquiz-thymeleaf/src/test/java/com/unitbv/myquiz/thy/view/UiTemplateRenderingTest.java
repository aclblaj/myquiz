package com.unitbv.myquiz.thy.view;

import com.unitbv.myquiz.api.dto.AuthorSummaryDto;
import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
import com.unitbv.myquiz.api.dto.QuestionDto;
import com.unitbv.myquiz.api.types.DuplicateComparisonStrategy;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.thy.pagination.PaginationView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockServletContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.security.web.servlet.support.csrf.CsrfRequestDataValueProcessor;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Renders real templates with synthetic data; no API, database or user session is used. */
class UiTemplateRenderingTest {
    private MockMvc mvc;
    private AnnotationConfigWebApplicationContext context;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(ViewConfiguration.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void closeContext() { context.close(); }

    @Configuration
    @EnableWebMvc
    static class ViewConfiguration {
        @Bean Fixtures fixtures() { return new Fixtures(); }
        @Bean CsrfRequestDataValueProcessor requestDataValueProcessor() { return new CsrfRequestDataValueProcessor(); }
        @Bean SpringResourceTemplateResolver templates(ApplicationContext context) {
        SpringResourceTemplateResolver templates = new SpringResourceTemplateResolver();
        templates.setApplicationContext(context);
        templates.setPrefix("classpath:/templates/");
        templates.setSuffix(".html");
        templates.setTemplateMode("HTML");
        templates.setCacheable(false);
        return templates;
        }
        @Bean SpringTemplateEngine engine(SpringResourceTemplateResolver templates) {
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(templates);
        return engine;
        }
        @Bean ThymeleafViewResolver views(SpringTemplateEngine engine) {
        ThymeleafViewResolver views = new ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8");
        return views;
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"courses/course-list", "authors/author-list", "question-banks/question-bank-list", "questions/question-list", "errors/error-list",
            "questions/question-editor-mc", "questions/question-editor-tf", "questions/duplicate-recompute", "admin/user-list",
            "admin/role-list", "admin/permission-list", "admin/data-management", "admin/role-add",
            "auth/login", "auth/register", "system/index", "system/help", "uploads/upload-excel", "uploads/upload-xml", "uploads/upload-archive",
            "uploads/upload-archive-folder", "courses/default-courses-form", "system/success", "error/403",
            "authors/author-details", "authors/author-edit", "courses/course-details", "courses/course-edit", "question-banks/question-bank-course",
            "question-banks/question-bank-details", "question-banks/question-bank-editor", "question-banks/question-bank-extended-details", "question-banks/question-bank-statistics",
            "questions/question-view", "questions/question-duplicates", "questions/question-correction", "system/database-statistics", "tools/check-pdf",
            "admin/user-edit", "admin/role-edit"})
    void rendersRepresentativePagesAndExportsBrowserFixtures(String view) throws Exception {
        String html = render(view, false);
        assertTrue(html.contains(view.equals("tools/check-pdf") ? "pdf-check-page" : "main-content"), view);
        assertTrue(html.contains("href=\"/css/styles.css\""), view + " must use the shared stylesheet");
        assertTrue(html.matches("(?s).*<body[^>]*class=\"[^\"]*ui-page[^\"]*\".*"),
                view + " must use the shared page root");
        assertTrue(html.contains("class=\"ui-skip-link\""), view + " must render the shared skip link");
        assertFalse(html.matches("(?s).*<style\\b.*"), view + " must not add page-local style blocks");
        assertFalse(html.matches("(?s).*\\sstyle\\s*=.*"), view + " must not add inline styles");
        assertFalse(html.contains("th:replace="), view + " must render every shared fragment");
        assertFalse(html.contains("th:field="), view);
        Path output = Path.of("target/ui-preview", Path.of(view).getFileName() + ".html");
        Files.createDirectories(output.getParent());
        Files.writeString(output, html);
    }

    @Test
    void sharedNavigationUsesNativeDisclosureMenusAndStatisticsRefreshLink() throws Exception {
        String html = render("system/database-statistics", false);

        assertTrue(html.contains("<details"));
        assertTrue(html.contains("<summary class=\"main-menu-trigger\""));
        assertFalse(html.contains("/js/navigation.js"));
        assertTrue(html.contains("href=\"/statistics\" class=\"btn btn-info\""));
    }

    @Test
    void multipleChoiceRetainsFractionalNegativeWeightsAndEscapesQuestionText() throws Exception {
        String html = render("questions/question-editor-mc", false);
        assertTrue(html.matches("(?s).*value=\"33\\.33333\"[^>]*selected[^>]*>33\\.33333.*"));
        assertTrue(html.matches("(?s).*value=\"-50\"[^>]*selected[^>]*>-50.*"));
        assertTrue(html.contains("&lt;script&gt;keep as text&lt;/script&gt;"));
        assertTrue(html.contains("name=\"_csrf\""));
        assertFalse(html.contains("Add Answer"));
    }

    @Test
    void trueFalseShowsOnlyTheCorrectAnswerChoice() throws Exception {
        String html = render("questions/question-editor-tf", false);
        assertTrue(html.matches("(?s).*value=\"False\"[^>]*selected[^>]*>False.*"));
        assertFalse(html.contains("name=\"weightTrue\""));
        assertFalse(html.contains("name=\"weightFalse\""));
        assertTrue(html.contains("other answer receives 0%"));
    }

    @Test
    void readOnlyUserDoesNotGetEditorOrCourseMutations() throws Exception {
        assertFalse(render("questions/question-editor-mc", true).contains(">Save question</button>"));
        assertFalse(render("courses/course-list", true).contains("Confirm course deletion"));
    }

    @Test
    void anonymousHomeRendersWithoutOptionalPermissionFlags() throws Exception {
        mvc.perform(get("/fixture").param("view", "system/index").param("anonymous", "true"))
                .andExpect(status().isOk());
    }

    private String render(String view, boolean readOnly) throws Exception {
        return mvc.perform(get("/fixture").requestAttr("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "fixture-csrf")).param("view", view).param("readOnly", String.valueOf(readOnly)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Controller
    static class Fixtures {
        @GetMapping("/fixture")
        String show(@RequestParam String view, @RequestParam(defaultValue = "false") boolean readOnly,
                    @RequestParam(defaultValue = "false") boolean anonymous, Model model) {
            QuestionDto question = new QuestionDto();
            question.setId(17L);
            question.setType(view.endsWith("-tf") ? QuestionType.TRUEFALSE : QuestionType.MULTICHOICE);
            question.setTitle("SQL & query safety");
            question.setText("<script>keep as text</script> Explain a SQL statement.");
            question.setAuthor(AuthorSummaryDto.builder().id(3L).name("Sample author").build());
            question.setCourse("BDD");
            question.setQuestionBankId(4L);
            question.setQuestionBankName("SQL fundamentals");
            question.setResponse1(view.endsWith("-tf") ? "False" : "First answer");
            question.setResponse2("Second answer"); question.setResponse3("Third answer"); question.setResponse4("Fourth answer");
            question.setWeightResponse1(33.33333); question.setWeightResponse2(-50.0);
            question.setWeightResponse3(-100.0); question.setWeightResponse4(0.0);
            question.setWeightTrue(-12.5); question.setWeightFalse(75.25);
            question.setAnswerReferenceText("A reference that must survive edits.");
            model.addAttribute("question", question);
            QuestionBankDto bank = new QuestionBankDto(); bank.setId(4L); bank.setName("SQL fundamentals"); bank.setCourse("BDD");
            model.addAttribute("questionBanks", new QuestionBankDto[]{bank});
            bank.setNoAuthors(0);
            model.addAttribute("questionBank", bank);
            CourseDto course = new CourseDto(7L, "BDD", "Distributed database systems", "2026-2027", "1");
            course.setQuestionBankCount(3);
            model.addAttribute("courses", List.of(course));
            if (view.equals("authors/author-list") || view.equals("errors/error-list") || view.equals("questions/question-list")) model.addAttribute("courses", List.of(Map.of("id", 7L, "name", "BDD")));
            model.addAttribute("filterCourses", List.of(course));
            model.addAttribute("course", view.equals("courses/course-edit") ? com.unitbv.myquiz.api.dto.CourseUpsertDto.from(course) : course);
            model.addAttribute("courseId", 7L);
            var author = new com.unitbv.myquiz.api.dto.AuthorDto(); author.setId(3L); author.setName("Sample author"); author.setInitials("SA");
            model.addAttribute("author", author);
            model.addAttribute("editMode", true);
            model.addAttribute("user", Map.of("id", 9L, "username", "fixture", "email", "fixture@example.invalid", "enabled", true, "createdAt", "2026-10-26"));
            model.addAttribute("role", Map.of("id", 2L, "name", "CONTENT_EDITOR", "description", "Synthetic role"));
            if (view.equals("system/database-statistics")) model.addAttribute("statistics", Map.of("Courses", 1L, "Questions", 4L));
            var correction = new com.unitbv.myquiz.api.dto.QuestionCorrectionDto(); correction.setOriginalQuestion(question);
            model.addAttribute("correctionDto", correction);
            model.addAttribute("years", List.of("2026-2027"));
            model.addAttribute("studyYears", com.unitbv.myquiz.api.types.StudyYear.values());
            model.addAttribute("availableStrategies", DuplicateComparisonStrategy.values());
            model.addAttribute("selectedStrategy", "string-equality");
            model.addAttribute("selectedCourseId", 7L);
            model.addAttribute("currentPage", 2); model.addAttribute("pageSize", 10);
            model.addAttribute("totalElements", 16L);
            model.addAttribute("pagination", PaginationView.of("/courses", 2, 10, 2, 16, Map.of("selectedCourseId", 7)));
            model.addAttribute("backToQuestionsUrl", "/questions?courseId=7&page=2&pageSize=10");
            model.addAttribute("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "fixture-csrf"));
            model.addAttribute("message", "Synthetic fixture for UI review.");
            model.addAttribute("menuPermissions", Map.ofEntries(
                    Map.entry("canReadCourse", true), Map.entry("canModifyCourse", !readOnly),
                    Map.entry("canReadQuiz", true), Map.entry("canModifyQuiz", !readOnly),
                    Map.entry("canReadQuestion", true), Map.entry("canModifyQuestion", !readOnly),
                    Map.entry("canReadAuthor", true), Map.entry("canModifyAuthor", !readOnly),
                    Map.entry("canUploadFiles", true), Map.entry("canUseAiTools", true),
                    Map.entry("canManageUsers", true), Map.entry("canManageRoles", true),
                    Map.entry("canViewExtendedStatistics", true), Map.entry("canCleanDatabase", true),
                    Map.entry("canBackupDatabase", true), Map.entry("canRestoreDatabase", true),
                    Map.entry("canExportXml", true), Map.entry("canReadQuestionErrors", true),
                    Map.entry("canModifyQuestionErrors", !readOnly), Map.entry("canManageQuestionDuplicates", true)));
            for (String name : Arrays.asList("authors", "authorList", "authorNames", "questionErrors", "users", "roles", "permissions", "questions", "recomputeHistory", "questionBankAuthors")) model.addAttribute(name, List.of());
            if (anonymous) {
                var flags = new java.util.HashMap<String, Boolean>();
                for (String key : ((Map<String, Boolean>) model.getAttribute("menuPermissions")).keySet()) flags.put(key, false);
                flags.remove("canManageQuestionDuplicates");
                model.addAttribute("menuPermissions", flags);
            }
            return view;
        }
    }
}
