package com.example.house_moving_service.modules.claim.service.impl;

import com.example.house_moving_service.common.exception.AppException;
import com.example.house_moving_service.common.exception.ErrorCode;
import com.example.house_moving_service.modules.claim.enums.ClaimFileType;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Định dạng minh chứng khiếu nại được nhận: ảnh JPEG / PNG / WEBP / HEIC (tối đa 10MB), video MP4 / MOV (tối đa 50MB).
 * Kiểm cả MIME, đuôi file và byte đầu (giống quy tắc tệp khảo sát của module survey, viết lại ở đây vì module khác
 * không được dùng class nội bộ của survey).
 */
@Component
class ClaimAttachmentPolicy {

    /** Số byte đầu file cần đọc để kiểm tra định dạng. */
    static final int HEADER_LENGTH = 16;

    private static final long MB = 1024L * 1024;
    private static final Map<ClaimFileType, Long> MAX_SIZE = Map.of(
            ClaimFileType.IMAGE, 10 * MB,
            ClaimFileType.VIDEO, 50 * MB);

    private static final Set<String> HEIC_BRANDS = Set.of("heic", "heix", "heim", "heis", "hevc", "mif1", "msf1");
    private static final Set<String> MOV_ATOMS = Set.of("moov", "mdat", "wide", "free", "skip");

    /** Một định dạng được phép: MIME chuẩn, loại, các đuôi chấp nhận (đuôi đầu tiên dùng khi sinh key), cách nhận diện byte đầu. */
    record Format(String contentType, ClaimFileType type, List<String> extensions, Predicate<byte[]> signature) {
        String defaultExtension() {
            return extensions.get(0);
        }
    }

    private static final List<Format> FORMATS = List.of(
            new Format("image/jpeg", ClaimFileType.IMAGE, List.of("jpg", "jpeg"),
                    h -> startsWith(h, 0xFF, 0xD8, 0xFF)),
            new Format("image/png", ClaimFileType.IMAGE, List.of("png"),
                    h -> startsWith(h, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
            new Format("image/webp", ClaimFileType.IMAGE, List.of("webp"),
                    h -> ascii(h, 0, 4).equals("RIFF") && ascii(h, 8, 4).equals("WEBP")),
            new Format("image/heic", ClaimFileType.IMAGE, List.of("heic"),
                    h -> ascii(h, 4, 4).equals("ftyp") && HEIC_BRANDS.contains(ascii(h, 8, 4))),
            new Format("video/mp4", ClaimFileType.VIDEO, List.of("mp4"),
                    h -> ascii(h, 4, 4).equals("ftyp")),
            new Format("video/quicktime", ClaimFileType.VIDEO, List.of("mov"),
                    h -> ascii(h, 4, 4).equals("ftyp") || MOV_ATOMS.contains(ascii(h, 4, 4))));

    /** Sai MIME / đuôi / byte đầu → ERR_FILE_INVALID_TYPE; quá dung lượng của loại đó → ERR_FILE_TOO_LARGE. */
    Format resolve(String declaredContentType, String originalFilename, long size, byte[] header) {
        String contentType = declaredContentType != null ? declaredContentType.toLowerCase(Locale.ROOT).trim() : "";
        Format format = FORMATS.stream()
                .filter(f -> f.contentType().equals(contentType))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.ERR_FILE_INVALID_TYPE, declaredContentType));
        String extension = extensionOf(originalFilename);
        if (!format.extensions().contains(extension)) {
            throw new AppException(ErrorCode.ERR_FILE_INVALID_TYPE, "đuôi ." + extension + " không khớp " + contentType);
        }
        if (size <= 0 || header == null || !format.signature().test(header)) {
            throw new AppException(ErrorCode.ERR_FILE_INVALID_TYPE, "nội dung file không đúng định dạng " + contentType);
        }
        if (size > MAX_SIZE.get(format.type())) {
            throw new AppException(ErrorCode.ERR_FILE_TOO_LARGE);
        }
        return format;
    }

    /** MIME của file đã lưu, suy từ đuôi của key (key do hệ thống sinh nên luôn có đuôi chuẩn). */
    Optional<String> contentTypeOfKey(String key) {
        String extension = extensionOf(key);
        return FORMATS.stream()
                .filter(f -> f.extensions().contains(extension))
                .map(Format::contentType)
                .findFirst();
    }

    private static String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot >= 0 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    private static boolean startsWith(byte[] header, int... expected) {
        if (header.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if ((header[i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static String ascii(byte[] header, int offset, int length) {
        if (header.length < offset + length) {
            return "";
        }
        return new String(Arrays.copyOfRange(header, offset, offset + length), StandardCharsets.US_ASCII);
    }
}
