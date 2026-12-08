package com.example.demo.service;

import com.example.demo.model.File;
import com.example.demo.repository.FileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class FileService {

    private final StorageService storageService;
    private final FileRepository fileRepository;

    public File upload(MultipartFile multipartFile) {
        String storedFilename = storageService.store(multipartFile);

        String originalFilename = multipartFile.getOriginalFilename() == null
                ? storedFilename
                : multipartFile.getOriginalFilename();

        File file = new File();
        file.setName(originalFilename);
        file.setFilePath(storedFilename);

        return fileRepository.save(file);
    }
}
