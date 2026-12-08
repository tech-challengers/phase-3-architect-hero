package br.com.architecthero.scheduling.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.LocalDateTime;

@Embeddable
public class ExamResultEmbeddable {

    @Column(name = "exam_name", nullable = false, length = 150)
    private String examName;

    @Column(name = "result", nullable = false, length = 65535)
    private String result;

    @Column(name = "performed_at", nullable = false)
    private LocalDateTime performedAt;

    @Column(name = "notes", length = 65535)
    private String notes;

    public ExamResultEmbeddable() {
    }

    public ExamResultEmbeddable(String examName, String result, LocalDateTime performedAt, String notes) {
        this.examName = examName;
        this.result = result;
        this.performedAt = performedAt;
        this.notes = notes;
    }

    public String getExamName() {
        return examName;
    }

    public void setExamName(String examName) {
        this.examName = examName;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public LocalDateTime getPerformedAt() {
        return performedAt;
    }

    public void setPerformedAt(LocalDateTime performedAt) {
        this.performedAt = performedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
