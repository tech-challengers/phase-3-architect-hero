package br.com.architecthero.scheduling.infrastructure.persistence.entity;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.enums.Specialty;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "appointments")
public class AppointmentJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "appointment_date_time", nullable = false)
    private LocalDateTime appointmentDateTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private AppointmentStatus status;

    @Column(name = "doctor_id", nullable = false)
    private UUID doctorId;

    @Column(name = "doctor_name", nullable = false, length = 150)
    private String doctorName;

    @Enumerated(EnumType.STRING)
    @Column(name = "specialty", nullable = false, length = 40)
    private Specialty specialty;

    @Column(name = "unit_id", nullable = false)
    private UUID unitId;

    @Column(name = "unit_name", nullable = false, length = 150)
    private String unitName;

    @Column(name = "unit_contact_email", nullable = false, length = 150)
    private String unitContactEmail;

    @Column(name = "unit_street", nullable = false, length = 200)
    private String unitStreet;

    @Column(name = "unit_number", nullable = false, length = 30)
    private String unitNumber;

    @Column(name = "unit_complement", length = 120)
    private String unitComplement;

    @Column(name = "unit_neighborhood", nullable = false, length = 120)
    private String unitNeighborhood;

    @Column(name = "unit_city", nullable = false, length = 120)
    private String unitCity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_state", nullable = false, length = 2)
    private BrazilianState unitState;

    @Column(name = "unit_zip_code", nullable = false, length = 8)
    private String unitZipCode;

    @Column(name = "patient_id", nullable = false)
    private UUID patientId;

    @Column(name = "patient_name", nullable = false, length = 150)
    private String patientName;

    @Column(name = "patient_email", nullable = false, length = 150)
    private String patientEmail;

    @Column(name = "patient_phone", nullable = false, length = 20)
    private String patientPhone;

    @Column(name = "beneficiary_name", nullable = false, length = 150)
    private String beneficiaryName;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "appointment_exams", joinColumns = @JoinColumn(name = "appointment_id"))
    @OrderColumn(name = "exam_order")
    private List<ExamResultEmbeddable> exams = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public AppointmentJpaEntity() {
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public LocalDateTime getAppointmentDateTime() {
        return appointmentDateTime;
    }

    public void setAppointmentDateTime(LocalDateTime appointmentDateTime) {
        this.appointmentDateTime = appointmentDateTime;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public void setStatus(AppointmentStatus status) {
        this.status = status;
    }

    public UUID getDoctorId() {
        return doctorId;
    }

    public void setDoctorId(UUID doctorId) {
        this.doctorId = doctorId;
    }

    public String getDoctorName() {
        return doctorName;
    }

    public void setDoctorName(String doctorName) {
        this.doctorName = doctorName;
    }

    public Specialty getSpecialty() {
        return specialty;
    }

    public void setSpecialty(Specialty specialty) {
        this.specialty = specialty;
    }

    public UUID getUnitId() {
        return unitId;
    }

    public void setUnitId(UUID unitId) {
        this.unitId = unitId;
    }

    public String getUnitName() {
        return unitName;
    }

    public void setUnitName(String unitName) {
        this.unitName = unitName;
    }

    public String getUnitContactEmail() {
        return unitContactEmail;
    }

    public void setUnitContactEmail(String unitContactEmail) {
        this.unitContactEmail = unitContactEmail;
    }

    public String getUnitStreet() {
        return unitStreet;
    }

    public void setUnitStreet(String unitStreet) {
        this.unitStreet = unitStreet;
    }

    public String getUnitNumber() {
        return unitNumber;
    }

    public void setUnitNumber(String unitNumber) {
        this.unitNumber = unitNumber;
    }

    public String getUnitComplement() {
        return unitComplement;
    }

    public void setUnitComplement(String unitComplement) {
        this.unitComplement = unitComplement;
    }

    public String getUnitNeighborhood() {
        return unitNeighborhood;
    }

    public void setUnitNeighborhood(String unitNeighborhood) {
        this.unitNeighborhood = unitNeighborhood;
    }

    public String getUnitCity() {
        return unitCity;
    }

    public void setUnitCity(String unitCity) {
        this.unitCity = unitCity;
    }

    public BrazilianState getUnitState() {
        return unitState;
    }

    public void setUnitState(BrazilianState unitState) {
        this.unitState = unitState;
    }

    public String getUnitZipCode() {
        return unitZipCode;
    }

    public void setUnitZipCode(String unitZipCode) {
        this.unitZipCode = unitZipCode;
    }

    public UUID getPatientId() {
        return patientId;
    }

    public void setPatientId(UUID patientId) {
        this.patientId = patientId;
    }

    public String getPatientName() {
        return patientName;
    }

    public void setPatientName(String patientName) {
        this.patientName = patientName;
    }

    public String getPatientEmail() {
        return patientEmail;
    }

    public void setPatientEmail(String patientEmail) {
        this.patientEmail = patientEmail;
    }

    public String getPatientPhone() {
        return patientPhone;
    }

    public void setPatientPhone(String patientPhone) {
        this.patientPhone = patientPhone;
    }

    public String getBeneficiaryName() {
        return beneficiaryName;
    }

    public void setBeneficiaryName(String beneficiaryName) {
        this.beneficiaryName = beneficiaryName;
    }

    public List<ExamResultEmbeddable> getExams() {
        return exams;
    }

    public void setExams(List<ExamResultEmbeddable> exams) {
        this.exams = exams;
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
}
