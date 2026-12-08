package com.example.demo.controller;

import com.example.demo.service.PptToPdfService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/convert")
@RequiredArgsConstructor
public class ConvertController {

    private final PptToPdfService pptToPdfService;

    /**
     * Upload file .ppt/.pptx, trả về file PDF để tải xuống.
     */
    @PostMapping(value = "/ppt-to-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<byte[]> pptToPdf(@RequestParam("file") MultipartFile file) {
        byte[] pdf = pptToPdfService.convert(file);

        String original = file.getOriginalFilename();
        String pdfName = original.substring(0, original.lastIndexOf('.')) + ".pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(pdfName, StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .contentLength(pdf.length)
                .body(pdf);
    }
}
