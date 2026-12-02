package com.papertrail.service;

import com.papertrail.dto.DocumentDto;
import com.papertrail.dto.PageResult;
import com.papertrail.dto.VersionDto;
import com.papertrail.entity.User;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Document CRUD, versioning, search, and downloads (interface).
 */
public interface DocumentService {

    PageResult<DocumentDto> search(User user, String q, String category, String tag,
                                   boolean mine, boolean includeDeleted, int page, int size);

    DocumentDto create(User user, MultipartFile file, String title, String description,
                       Long categoryId, String tags, String ip);

    DocumentDto get(User user, long id, String ip);

    DocumentDto addVersion(User user, long id, MultipartFile file, String ip);

    DocumentDto updateMetadata(User user, long id, String title, String description,
                               Long categoryId, String tags, boolean clearCategory, String ip);

    void softDelete(User user, long id, String ip);

    DocumentDto restore(User user, long id, String ip);

    /** Version list for a document (no access record — like the reference). */
    List<VersionDto> listVersions(User user, long id);

    /** Download one version's bytes (also writes the DOWNLOAD access record). */
    Download download(User user, long id, Integer versionNo, String ip);

    /** File bytes + the name the browser should save them as. */
    record Download(Resource resource, String fileName) {
    }
}
