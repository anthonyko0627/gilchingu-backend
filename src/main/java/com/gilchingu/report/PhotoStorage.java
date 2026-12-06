package com.gilchingu.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.gilchingu.common.ApiException;
import com.gilchingu.config.GilchinguProperties;

/**
 * 제보 사진을 서버 폴더(UPLOAD_DIR)에 저장한다. 파일 이름은 임의로 새로 만든다.
 * 확장자나 Content-Type 을 믿지 않고 파일 앞부분(매직 바이트)으로 이미지인지 확인한다.
 */
@Component
public class PhotoStorage {

    private final Path root;

    public PhotoStorage(GilchinguProperties properties) {
        this.root = Paths.get(properties.upload().dir(), "reports").toAbsolutePath().normalize();
    }

    /** 저장하고 상대 경로(reports/파일이름)를 돌려준다. 사진이 없으면 null. */
    public String save(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            return null;
        }
        byte[] bytes;
        try {
            bytes = photo.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", "사진을 읽지 못했어요.");
        }
        ImageType type = ImageType.detect(bytes);
        if (type == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", "사진은 JPG, PNG, WEBP, HEIC 파일만 올릴 수 있어요.");
        }
        String fileName = UUID.randomUUID() + "." + type.extension;
        try {
            Files.createDirectories(root);
            Files.write(root.resolve(fileName), bytes);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PHOTO_SAVE_FAILED", "사진을 저장하지 못했어요.");
        }
        return "reports/" + fileName;
    }

    public Photo load(String relativePath) {
        if (relativePath == null || !relativePath.startsWith("reports/")) {
            return null;
        }
        Path file = root.resolve(relativePath.substring("reports/".length())).normalize();
        if (!file.startsWith(root) || !Files.exists(file)) {
            return null;
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            ImageType type = ImageType.detect(bytes);
            return new Photo(bytes, type == null ? MediaType.APPLICATION_OCTET_STREAM : type.mediaType);
        } catch (IOException e) {
            return null;
        }
    }

    public void delete(String relativePath) {
        if (relativePath == null || !relativePath.startsWith("reports/")) {
            return;
        }
        Path file = root.resolve(relativePath.substring("reports/".length())).normalize();
        if (file.startsWith(root)) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                // 지우지 못해도 제보 처리에는 문제가 없다
            }
        }
    }

    public record Photo(byte[] bytes, MediaType mediaType) {
    }

    enum ImageType {
        JPEG("jpg", MediaType.IMAGE_JPEG),
        PNG("png", MediaType.IMAGE_PNG),
        WEBP("webp", MediaType.parseMediaType("image/webp")),
        HEIC("heic", MediaType.parseMediaType("image/heic"));

        final String extension;
        final MediaType mediaType;

        ImageType(String extension, MediaType mediaType) {
            this.extension = extension;
            this.mediaType = mediaType;
        }

        static ImageType detect(byte[] b) {
            if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
                return JPEG;
            }
            if (b.length >= 8 && Arrays.equals(Arrays.copyOf(b, 8),
                    new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})) {
                return PNG;
            }
            if (b.length >= 12 && ascii(b, 0, 4).equals("RIFF") && ascii(b, 8, 12).equals("WEBP")) {
                return WEBP;
            }
            if (b.length >= 12 && ascii(b, 4, 8).equals("ftyp")) {
                String brand = ascii(b, 8, 12);
                if (brand.startsWith("hei") || brand.startsWith("hev") || brand.equals("mif1") || brand.equals("msf1")) {
                    return HEIC;
                }
            }
            return null;
        }

        private static String ascii(byte[] b, int from, int to) {
            return new String(b, from, to - from, java.nio.charset.StandardCharsets.US_ASCII);
        }
    }
}
