package com.schooleERP.service;

import com.schooleERP.dto.StudentAcademicEnrollmentCreateRequest;
import com.schooleERP.dto.StudentAcademicEnrollmentResponse;
import com.schooleERP.dto.StudentAdmissionRequest;
import com.schooleERP.dto.StudentAdmissionResponse;
import com.schooleERP.entity.AcademicYear;
import com.schooleERP.entity.ClassSection;
import com.schooleERP.entity.Standard;
import com.schooleERP.entity.Student;
import com.schooleERP.entity.StudentAcademicEnrollment;
import com.schooleERP.enums.EnrollmentStatus;
import com.schooleERP.enums.StudentStatus;
import com.schooleERP.repository.StudentAcademicEnrollmentRepo;
import com.schooleERP.repository.StudentAdmissionRepo;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource("classpath:application-test.properties")
@AutoConfigureMockMvc
@Transactional
class InitialEnrollmentTest {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 6, 1);
    private static final LocalDate LAST_DAY = LocalDate.of(2027, 5, 31);

    @Autowired private StudentAcademicEnrollmentService service;
    @Autowired private StudentAcademicEnrollmentRepo enrollments;
    @Autowired private StudentAdmissionService admissions;
    @Autowired private StudentAdmissionRepo admissionRepo;
    @Autowired private MockMvc mvc;
    @Autowired private EntityManager em;
    @Autowired private TransactionTemplate transactions;

    private Student student;
    private ClassSection section;
    private Standard standard;
    private AcademicYear year;
    private boolean fixtureCommitted;

    @BeforeEach
    void setUpStudent() {
        String reference = UUID.randomUUID().toString().substring(0, 18);
        year = new AcademicYear();
        year.setAcademicYear(reference);
        year.setStartDate(FIRST_DAY);
        year.setEndDate(LAST_DAY);
        em.persist(year);
        standard = new Standard();
        standard.setStandardName(reference);
        standard.setDisplayOrder(1);
        em.persist(standard);
        section = createSection("A");

        student = new Student();
        student.setAdmissionNumber(reference);
        student.setFirstName("Asha");
        student.setLastName("Patil");
        student.setDateOfBirth(LocalDate.of(2018, 1, 1));
        student.setGender("Female");
        student.setClassSection(section);
        em.persist(student);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void createsFirstOpenRecordOnEitherYearBoundary(boolean firstDay) {
        commitFixture();
        LocalDate date = firstDay ? FIRST_DAY : LAST_DAY;
        StudentAcademicEnrollmentCreateRequest request = request(date);
        request.setRemarks("Admission");
        StudentAcademicEnrollmentResponse result = service.createInitialEnrollment(request);
        StudentAcademicEnrollmentResponse stored = service.findOpenEnrollmentByStudentId(student.getId()).orElseThrow();
        assertThat(stored.getId()).isEqualTo(result.getId());
        assertThat(stored.getStudentId()).isEqualTo(student.getId());
        assertThat(stored.getStudentName()).isEqualTo("Asha Patil");
        assertThat(stored.getClassSectionId()).isEqualTo(section.getId());
        assertThat(stored.getStandardId()).isEqualTo(standard.getId());
        assertThat(stored.getAcademicYearId()).isEqualTo(year.getId());
        assertThat(stored.getEnrollmentDate()).isEqualTo(date);
        assertThat(stored.getEndDate()).isNull();
        assertThat(stored.getEnrollmentStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(stored.getRemarks()).isEqualTo("Admission");
        assertThat(result.getCreatedAt()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rejectsExistingOpenOrClosedHistory(boolean closed) {
        Long id = service.createInitialEnrollment(request(FIRST_DAY)).getId();
        if (closed) {
            StudentAcademicEnrollment row = em.find(StudentAcademicEnrollment.class, id);
            row.setEndDate(FIRST_DAY.plusDays(10));
            row.setEnrollmentStatus(EnrollmentStatus.TRANSFERRED);
            em.flush();
        }
        assertRejected(request(FIRST_DAY.plusMonths(1)), HttpStatus.CONFLICT);
        assertThat(service.getStudentAcademicHistory(student.getId())).hasSize(1);
    }

    @Test
    void rejectsInvalidInputAndUnknownIds() {
        assertRejected(null, HttpStatus.BAD_REQUEST);
        assertRejected(request(null), HttpStatus.BAD_REQUEST);
        assertRejected(request(FIRST_DAY.minusDays(1)), HttpStatus.BAD_REQUEST);
        assertRejected(request(LAST_DAY.plusDays(1)), HttpStatus.BAD_REQUEST);
        StudentAcademicEnrollmentCreateRequest request = request(FIRST_DAY);
        request.setRemarks("x".repeat(501));
        assertRejected(request, HttpStatus.BAD_REQUEST);
        request.setRemarks(null);
        request.setStudentId(null);
        assertRejected(request, HttpStatus.BAD_REQUEST);
        request.setStudentId(Long.MAX_VALUE);
        assertRejected(request, HttpStatus.NOT_FOUND);
        request.setStudentId(student.getId());
        request.setClassSectionId(0L);
        assertRejected(request, HttpStatus.BAD_REQUEST);
        request.setClassSectionId(Long.MAX_VALUE);
        assertRejected(request, HttpStatus.NOT_FOUND);
        assertThat(service.getStudentAcademicHistory(student.getId())).isEmpty();
    }

    @Test
    void rejectsAnotherSectionAndAnInactiveStudent() {
        StudentAcademicEnrollmentCreateRequest wrongSection = request(FIRST_DAY);
        wrongSection.setClassSectionId(createSection("B").getId());
        assertRejected(wrongSection, HttpStatus.CONFLICT);
        assertThat(student.getClassSection().getId()).isEqualTo(section.getId());
        student.setStatus(StudentStatus.GRADUATED);
        student.setActive(false);
        em.flush();
        assertRejected(request(FIRST_DAY), HttpStatus.CONFLICT);
        assertThat(service.getStudentAcademicHistory(student.getId())).isEmpty();
    }

    @Test
    void concurrentFirstEnrollmentsCommitOnlyOneRow() throws Exception {
        commitFixture();
        ExecutorService workers = Executors.newFixedThreadPool(2);
        CountDownLatch firstInserted = new CountDownLatch(1);
        CountDownLatch secondHasReadHistory = new CountDownLatch(1);
        try {
            Future<?> first = workers.submit(() -> transactions.executeWithoutResult(status -> {
                service.createInitialEnrollment(request(FIRST_DAY));
                firstInserted.countDown();
                await(secondHasReadHistory);
            }));
            Future<?> second = workers.submit(() -> {
                await(firstInserted);
                assertThatExceptionOfType(ResponseStatusException.class)
                        .isThrownBy(() -> transactions.executeWithoutResult(status -> {
                            // Establish a snapshot before the first writer commits.
                            assertThat(service.getStudentAcademicHistory(student.getId())).isEmpty();
                            secondHasReadHistory.countDown();
                            service.createInitialEnrollment(request(FIRST_DAY));
                        }))
                        .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
            });
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
            assertThat(service.getStudentAcademicHistory(student.getId())).hasSize(1);
        } finally {
            workers.shutdownNow();
            workers.awaitTermination(15, TimeUnit.SECONDS);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "COMPLETED"})
    void confirmedAdmissionCreatesOneOpenEnrollment(String status) {
        commitFixture();
        StudentAdmissionRequest request = admissionRequest(status);
        StudentAdmissionResponse admission = admissions.createAdmission(request);
        admissions.updateAdmission(admission.getId(), request);
        assertThat(service.getStudentAcademicHistory(student.getId())).singleElement().satisfies(row -> {
            assertThat(row.getEnrollmentDate()).isEqualTo(FIRST_DAY);
            assertThat(row.getClassSectionId()).isEqualTo(section.getId());
            assertThat(row.getEnrollmentStatus()).isEqualTo(EnrollmentStatus.ENROLLED);
            assertThat(row.getEndDate()).isNull();
        });
    }

    @Test
    void pendingAdmissionStartsHistoryOnlyWhenConfirmed() {
        commitFixture();
        StudentAdmissionRequest request = admissionRequest("PENDING");
        Long id = admissions.createAdmission(request).getId();
        assertThat(service.getStudentAcademicHistory(student.getId())).isEmpty();
        request.setAdmissionStatus("ACTIVE");
        request.setAdmissionDate(FIRST_DAY.minusDays(1));
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> admissions.updateAdmission(id, request))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(admissions.getAdmissionById(id).getAdmissionStatus()).isEqualTo("PENDING");
        assertThat(service.getStudentAcademicHistory(student.getId())).isEmpty();
        request.setAdmissionDate(FIRST_DAY);
        admissions.updateAdmission(id, request);
        admissions.updateAdmission(id, request);
        assertThat(service.getStudentAcademicHistory(student.getId())).hasSize(1);
    }

    @Test
    void cannotReassignAConfirmedAdmissionWithEnrollmentHistory() {
        StudentAdmissionRequest request = admissionRequest("ACTIVE");
        Long admissionId = admissions.createAdmission(request).getId();
        Student another = new Student();
        another.setAdmissionNumber("other-" + student.getAdmissionNumber());
        another.setFirstName("Sana");
        another.setLastName("Patil");
        another.setDateOfBirth(student.getDateOfBirth());
        another.setGender(student.getGender());
        another.setClassSection(section);
        em.persist(another);
        request.setStudentId(another.getId());
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> admissions.updateAdmission(admissionId, request))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(admissions.getAdmissionById(admissionId).getStudentId()).isEqualTo(student.getId());
        assertThat(service.getStudentAcademicHistory(another.getId())).isEmpty();
    }

    @Test
    void confirmedAdmissionReusesMatchingHistoryAndRejectsAConflictingDate() {
        commitFixture();
        Long enrollmentId = service.createInitialEnrollment(request(FIRST_DAY)).getId();
        StudentAdmissionRequest request = admissionRequest("ACTIVE");
        request.setAdmissionDate(FIRST_DAY.plusDays(1));
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> admissions.createAdmission(request))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(admissionRepo.existsByStudentId(student.getId())).isFalse();
        request.setAdmissionDate(FIRST_DAY);
        admissions.createAdmission(request);
        assertThat(service.getStudentAcademicHistory(student.getId()))
                .extracting(StudentAcademicEnrollmentResponse::getId).containsExactly(enrollmentId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "PRINCIPAL"})
    void enrollmentPostValidatesInputAccessAndDuplicates(String role) throws Exception {
        commitFixture();
        String path = "/api/student-academic-enrollments";
        String body = """
                {"studentId":%d,"classSectionId":%d,"enrollmentDate":"%s"}
                """.formatted(student.getId(), section.getId(), FIRST_DAY);
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(path).with(user("reader").roles("TEACHER")).contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path).with(user("writer").roles(role)).contentType(MediaType.APPLICATION_JSON)
                        .content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post(path).with(user("writer").roles(role)).contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.enrollmentStatus").value("ENROLLED"));
        mvc.perform(post(path).with(user("writer").roles(role)).contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isConflict());
    }

    private StudentAdmissionRequest admissionRequest(String status) {
        return new StudentAdmissionRequest(student.getId(), year.getId(), standard.getId(),
                section.getId(), FIRST_DAY, status, "Admission");
    }

    private void commitFixture() {
        // Make this test's rows visible to independent service transactions.
        TestTransaction.flagForCommit();
        TestTransaction.end();
        fixtureCommitted = true;
    }

    @AfterEach
    void removeCommittedFixture() {
        if (fixtureCommitted) {
            transactions.executeWithoutResult(status -> {
                enrollments.deleteAll(enrollments.findByStudent_IdOrderByEnrollmentDateDescIdDesc(student.getId()));
                admissionRepo.findByStudentId(student.getId()).ifPresent(admissionRepo::delete);
                em.remove(em.find(Student.class, student.getId()));
                em.remove(em.find(ClassSection.class, section.getId()));
                em.remove(em.find(Standard.class, standard.getId()));
                em.remove(em.find(AcademicYear.class, year.getId()));
            });
        }
    }

    private ClassSection createSection(String name) {
        ClassSection result = new ClassSection();
        result.setAcademicYear(year);
        result.setStandard(standard);
        result.setSectionName(name);
        em.persist(result);
        return result;
    }

    private StudentAcademicEnrollmentCreateRequest request(LocalDate date) {
        StudentAcademicEnrollmentCreateRequest request = new StudentAcademicEnrollmentCreateRequest();
        request.setStudentId(student.getId());
        request.setClassSectionId(section.getId());
        request.setEnrollmentDate(date);
        return request;
    }

    private void assertRejected(StudentAcademicEnrollmentCreateRequest request, HttpStatus status) {
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.createInitialEnrollment(request))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(status));
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Enrollment test interrupted", e);
        }
    }
}
