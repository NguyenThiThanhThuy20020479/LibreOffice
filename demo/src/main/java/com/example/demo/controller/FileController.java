package com.example.demo.controller;

import com.example.demo.dto.FileUploadResponse;
import com.example.demo.model.File;
import com.example.demo.service.FileService;
import com.example.demo.service.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {

    private final StorageService storageService;
    private final FileService fileService;

    @PostMapping("/upload")
    public ResponseEntity<FileUploadResponse> upload(@RequestParam("file") MultipartFile file) {
        File savedFile = fileService.upload(file);
        String url = "/api/files/" + savedFile.getFilePath();
        return ResponseEntity.ok(new FileUploadResponse(savedFile.getId(), savedFile.getName(), url));
    }

    @GetMapping("/{*filename}")
    public ResponseEntity<InputStreamResource> download(@PathVariable String filename) {
        filename = filename.startsWith("/") ? filename.substring(1) : filename;
        InputStreamResource resource = new InputStreamResource(storageService.load(filename));

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(resource);
    }
}
