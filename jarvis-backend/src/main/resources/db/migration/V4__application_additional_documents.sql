-- V4: Persist optional additional supporting document IDs (certificates, cover letters, marksheets, etc.) on applications
ALTER TABLE applications ADD COLUMN additional_document_ids TEXT;
