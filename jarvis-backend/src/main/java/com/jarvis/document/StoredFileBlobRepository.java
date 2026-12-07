package com.jarvis.document;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredFileBlobRepository extends JpaRepository<StoredFileBlob, String> {
}
