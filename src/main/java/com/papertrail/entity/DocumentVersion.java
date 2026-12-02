package com.papertrail.entity;

/**
 * One immutable version of a document. Versions are never updated or deleted
 * (UNIQUE(document_id, version_no)) — history cannot be rewritten.
 */
public class DocumentVersion extends BaseEntity {
    private Long documentId;
    private int versionNo;
    private String filePath;   // relative to the uploads dir, e.g. "12/v3_<uuid>.pdf"
    private String fileName;   // original client file name
    private long fileSize;
    private String checksum;   // SHA-256 hex of the file bytes
    private Long uploadedBy;
    private String uploadedAt;
    private String uploaderName; // joined for display

    public Long getDocumentId() { return documentId; }
    public void setDocumentId(Long documentId) { this.documentId = documentId; }
    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }
    public String getChecksum() { return checksum; }
    public void setChecksum(String checksum) { this.checksum = checksum; }
    public Long getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(Long uploadedBy) { this.uploadedBy = uploadedBy; }
    public String getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(String uploadedAt) { this.uploadedAt = uploadedAt; }
    public String getUploaderName() { return uploaderName; }
    public void setUploaderName(String uploaderName) { this.uploaderName = uploaderName; }
}
