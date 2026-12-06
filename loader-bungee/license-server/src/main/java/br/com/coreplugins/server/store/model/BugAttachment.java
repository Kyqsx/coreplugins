package br.com.coreplugins.server.store.model;

import jakarta.persistence.*;

import java.time.Instant;

/** Anexo de um report (print ou log). Os bytes ficam no PostgreSQL, como os jars e as imagens dos plugins. */
@Entity
@Table(name = "bug_attachments", indexes = @Index(name = "idx_bug_attachments_report", columnList = "report_id"))
public class BugAttachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "report_id", nullable = false)
    private Long reportId;
    @Column(nullable = false, length = 100)
    private String fileName;
    @Column(nullable = false, length = 32)
    private String contentType;
    @Column(nullable = false)
    private int sizeBytes;
    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] data;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected BugAttachment() {
    }

    public BugAttachment(Long reportId, String fileName, String contentType, byte[] data) {
        this.reportId = reportId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = data.length;
        this.data = data;
    }

    public Long getId() { return id; }
    public Long getReportId() { return reportId; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public int getSizeBytes() { return sizeBytes; }
    public byte[] getData() { return data; }
}
