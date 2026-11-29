package com.evconnect.service;

import com.evconnect.web.ApiException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileStorage {
    private final Path dir;

    public FileStorage(@Value("${app.upload-dir}") String dir) {
        this.dir = Path.of(dir).toAbsolutePath();
    }

    /** Saves a JPEG, PNG or WEBP image under a random name. The type is read from the file's own bytes. */
    public String saveImage(MultipartFile file) {
        try {
            byte[] b = file.getBytes();
            String ext = extension(b);
            if (ext == null) throw ApiException.bad("Only JPG, PNG or WEBP images are allowed");
            Files.createDirectories(dir);
            String name = UUID.randomUUID() + ext;
            Files.write(dir.resolve(name), b);
            return "/uploads/" + name;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String extension(byte[] b) {
        if (b.length < 12) return null;
        if ((b[0] & 0xff) == 0xFF && (b[1] & 0xff) == 0xD8) return ".jpg";
        if ((b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return ".png";
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E') return ".webp";
        return null;
    }
}
