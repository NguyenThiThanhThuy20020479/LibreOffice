package com.example.demo.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jodconverter.core.DocumentConverter;
import org.jodconverter.core.document.DefaultDocumentFormatRegistry;
import org.jodconverter.core.document.DocumentFormat;
import org.jodconverter.core.office.OfficeException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Chuyển file PowerPoint (.ppt / .pptx) sang PDF bằng JODConverter + LibreOffice.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PptToPdfService {

    private final DocumentConverter documentConverter;

    public byte[] convert(MultipartFile file) {
        DocumentFormat sourceFormat = validateAndGetFormat(file);

        try (InputStream in = file.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            documentConverter
                    .convert(in)
                    .as(sourceFormat)
                    .to(out)
                    .as(DefaultDocumentFormatRegistry.PDF)
                    .execute();

            return out.toByteArray();
        } catch (OfficeException e) {
            log.error("JODConverter convert thất bại: {}", file.getOriginalFilename(), e);
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Không thể chuyển file PowerPoint sang PDF", e);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi đọc file upload", e);
        }
    }

    private DocumentFormat validateAndGetFormat(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File rỗng");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (name.endsWith(".pptx")) {
            return DefaultDocumentFormatRegistry.PPTX;
        }
        if (name.endsWith(".ppt")) {
            return DefaultDocumentFormatRegistry.PPT;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ hỗ trợ file .ppt hoặc .pptx");
    }
}
