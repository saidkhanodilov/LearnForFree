#include "inspector.hpp"

#include <array>
#include <cstdio>
#include <fstream>
#include <sstream>
#include <stdexcept>

namespace lff {
namespace {

bool startsWith(const std::string& s, std::size_t offset, const char* magic, std::size_t len) {
    return s.size() >= offset + len && s.compare(offset, len, magic, len) == 0;
}

std::uint32_t readU32(const unsigned char* p) {
    return (std::uint32_t(p[0]) << 24) | (std::uint32_t(p[1]) << 16) |
           (std::uint32_t(p[2]) << 8) | std::uint32_t(p[3]);
}

std::uint64_t readU64(const unsigned char* p) {
    return (std::uint64_t(readU32(p)) << 32) | readU32(p + 4);
}

// Accepts the text formats admins realistically upload (txt, md, csv, code):
// valid UTF-8 with no NUL bytes and few control characters.
bool looksLikeText(const std::string& head) {
    if (head.empty()) return false;
    std::size_t i = 0, control = 0;
    const std::size_t n = head.size();
    while (i < n) {
        const auto c = static_cast<unsigned char>(head[i]);
        if (c == 0) return false;
        if (c < 0x80) {
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t' && c != '\f') ++control;
            ++i;
            continue;
        }
        std::size_t extra;
        if ((c & 0xE0) == 0xC0) extra = 1;
        else if ((c & 0xF0) == 0xE0) extra = 2;
        else if ((c & 0xF8) == 0xF0) extra = 3;
        else return false;
        // A multi-byte sequence cut off by the end of the sample is fine.
        if (i + extra >= n) break;
        for (std::size_t k = 1; k <= extra; ++k) {
            if ((static_cast<unsigned char>(head[i + k]) & 0xC0) != 0x80) return false;
        }
        i += extra + 1;
    }
    return control * 100 <= n;  // at most 1% stray control characters
}

Inspection make(const char* type, const char* mime, Category cat) {
    Inspection r;
    r.type = type;
    r.mime = mime;
    r.category = cat;
    return r;
}

void appendEscaped(std::ostringstream& out, const std::string& s) {
    for (char ch : s) {
        switch (ch) {
            case '"': out << "\\\""; break;
            case '\\': out << "\\\\"; break;
            default:
                if (static_cast<unsigned char>(ch) < 0x20) {
                    char buf[8];
                    std::snprintf(buf, sizeof buf, "\\u%04x", ch);
                    out << buf;
                } else {
                    out << ch;
                }
        }
    }
}

}  // namespace

const char* categoryName(Category c) {
    switch (c) {
        case Category::Video: return "video";
        case Category::Audio: return "audio";
        case Category::Image: return "image";
        case Category::Document: return "document";
        case Category::Archive: return "archive";
        case Category::Text: return "text";
        case Category::Executable: return "executable";
        case Category::Unknown: break;
    }
    return "unknown";
}

Inspection sniff(const std::string& h) {
    // Executables first: these are always rejected by the backend.
    if (startsWith(h, 0, "MZ", 2)) return make("exe", "application/x-msdownload", Category::Executable);
    if (startsWith(h, 0, "\x7f" "ELF", 4)) return make("elf", "application/x-elf", Category::Executable);
    if (h.size() >= 4) {
        const auto m = readU32(reinterpret_cast<const unsigned char*>(h.data()));
        if (m == 0xFEEDFACE || m == 0xFEEDFACF || m == 0xCEFAEDFE || m == 0xCFFAEDFE || m == 0xCAFEBABE)
            return make("macho", "application/x-mach-binary", Category::Executable);
    }
    if (startsWith(h, 0, "#!", 2)) return make("script", "text/x-shellscript", Category::Executable);

    if (startsWith(h, 0, "%PDF-", 5)) return make("pdf", "application/pdf", Category::Document);
    if (startsWith(h, 0, "\x89PNG\r\n\x1a\n", 8)) return make("png", "image/png", Category::Image);
    if (startsWith(h, 0, "\xFF\xD8\xFF", 3)) return make("jpeg", "image/jpeg", Category::Image);
    if (startsWith(h, 0, "GIF87a", 6) || startsWith(h, 0, "GIF89a", 6))
        return make("gif", "image/gif", Category::Image);
    if (startsWith(h, 0, "RIFF", 4) && startsWith(h, 8, "WEBP", 4))
        return make("webp", "image/webp", Category::Image);
    if (startsWith(h, 0, "RIFF", 4) && startsWith(h, 8, "WAVE", 4))
        return make("wav", "audio/wav", Category::Audio);

    // ISO base media (MP4 / MOV / M4A): "ftyp" box at offset 4.
    if (startsWith(h, 4, "ftyp", 4)) {
        if (startsWith(h, 8, "qt  ", 4)) return make("mov", "video/quicktime", Category::Video);
        if (startsWith(h, 8, "M4A ", 4)) return make("m4a", "audio/mp4", Category::Audio);
        return make("mp4", "video/mp4", Category::Video);
    }
    // Matroska / WebM: EBML header, doctype tells them apart.
    if (startsWith(h, 0, "\x1A\x45\xDF\xA3", 4)) {
        if (h.find("webm") != std::string::npos) return make("webm", "video/webm", Category::Video);
        return make("mkv", "video/x-matroska", Category::Video);
    }
    if (startsWith(h, 0, "ID3", 3) ||
        (h.size() >= 2 && static_cast<unsigned char>(h[0]) == 0xFF &&
         (static_cast<unsigned char>(h[1]) & 0xE0) == 0xE0))
        return make("mp3", "audio/mpeg", Category::Audio);

    // ZIP container: also covers docx/xlsx/pptx; the backend checks the extension.
    if (startsWith(h, 0, "PK\x03\x04", 4) || startsWith(h, 0, "PK\x05\x06", 4))
        return make("zip", "application/zip", Category::Archive);

    if (looksLikeText(h)) return make("text", "text/plain; charset=utf-8", Category::Text);
    return make("unknown", "application/octet-stream", Category::Unknown);
}

std::optional<double> mp4Duration(const std::string& path) {
    std::ifstream in(path, std::ios::binary);
    if (!in) return std::nullopt;
    in.seekg(0, std::ios::end);
    const std::uint64_t fileSize = static_cast<std::uint64_t>(in.tellg());

    // Walk boxes in [start, end). Descends into "moov" to find "mvhd".
    std::uint64_t pos = 0, end = fileSize;
    bool inMoov = false;
    for (int guard = 0; guard < 10000 && pos + 8 <= end; ++guard) {
        unsigned char hdr[16];
        in.seekg(static_cast<std::streamoff>(pos));
        if (!in.read(reinterpret_cast<char*>(hdr), 8)) return std::nullopt;
        std::uint64_t size = readU32(hdr);
        const std::string type(reinterpret_cast<char*>(hdr + 4), 4);
        std::uint64_t headerLen = 8;
        if (size == 1) {  // 64-bit "largesize" follows
            if (!in.read(reinterpret_cast<char*>(hdr + 8), 8)) return std::nullopt;
            size = readU64(hdr + 8);
            headerLen = 16;
        } else if (size == 0) {  // box extends to end of file/parent
            size = end - pos;
        }
        if (size < headerLen || pos + size > end) return std::nullopt;

        if (!inMoov && type == "moov") {
            inMoov = true;
            end = pos + size;
            pos += headerLen;
            continue;
        }
        if (inMoov && type == "mvhd") {
            unsigned char body[32];
            in.seekg(static_cast<std::streamoff>(pos + headerLen));
            if (!in.read(reinterpret_cast<char*>(body), 1)) return std::nullopt;
            const int version = body[0];
            const std::size_t need = version == 1 ? 3 + 8 + 8 + 4 + 8 : 3 + 4 + 4 + 4 + 4;
            if (!in.read(reinterpret_cast<char*>(body + 1), static_cast<std::streamsize>(need)))
                return std::nullopt;
            std::uint32_t timescale;
            std::uint64_t duration;
            if (version == 1) {
                timescale = readU32(body + 1 + 3 + 16);
                duration = readU64(body + 1 + 3 + 20);
            } else {
                timescale = readU32(body + 1 + 3 + 8);
                duration = readU32(body + 1 + 3 + 12);
            }
            if (timescale == 0) return std::nullopt;
            return static_cast<double>(duration) / timescale;
        }
        pos += size;
    }
    return std::nullopt;
}

Inspection inspectFile(const std::string& path) {
    std::ifstream in(path, std::ios::binary);
    if (!in) throw std::runtime_error("cannot open file");
    std::array<char, 8192> buf{};
    in.read(buf.data(), buf.size());
    const auto got = static_cast<std::size_t>(in.gcount());
    Inspection r = sniff(std::string(buf.data(), got));

    in.clear();
    in.seekg(0, std::ios::end);
    r.sizeBytes = static_cast<std::uint64_t>(in.tellg());

    if (r.type == "mp4" || r.type == "mov") r.durationSeconds = mp4Duration(path);
    return r;
}

std::string toJson(const Inspection& r) {
    std::ostringstream out;
    out << "{\"type\":\"";
    appendEscaped(out, r.type);
    out << "\",\"mime\":\"";
    appendEscaped(out, r.mime);
    out << "\",\"category\":\"" << categoryName(r.category) << "\",\"sizeBytes\":" << r.sizeBytes
        << ",\"durationSeconds\":";
    if (r.durationSeconds) {
        char buf[32];
        std::snprintf(buf, sizeof buf, "%.3f", *r.durationSeconds);
        out << buf;
    } else {
        out << "null";
    }
    out << '}';
    return out.str();
}

}  // namespace lff
