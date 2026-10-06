// lff-inspect: content-based file inspection for LearnForFree uploads.
//
// The Java backend never trusts a client-supplied file name or Content-Type.
// Every upload is handed to this tool, which identifies the file from its
// actual bytes (magic numbers) and, for MP4/MOV video, reads the duration
// straight from the container's `mvhd` box.
#pragma once

#include <cstdint>
#include <optional>
#include <string>

namespace lff {

enum class Category { Video, Audio, Image, Document, Archive, Text, Executable, Unknown };

struct Inspection {
    std::string type;       // short id: "mp4", "pdf", "png", ...
    std::string mime;       // canonical MIME type we will store the file with
    Category category = Category::Unknown;
    std::uint64_t sizeBytes = 0;
    std::optional<double> durationSeconds;  // videos only, when parseable
};

// Identify a file from its first bytes. `head` should hold up to 8 KiB.
Inspection sniff(const std::string& head);

// Full inspection of a file on disk. Throws std::runtime_error on I/O failure.
Inspection inspectFile(const std::string& path);

// Parse the duration of an ISO-BMFF (MP4/MOV) file. Returns nullopt if the
// file has no readable moov/mvhd box.
std::optional<double> mp4Duration(const std::string& path);

const char* categoryName(Category c);

std::string toJson(const Inspection& r);

}  // namespace lff
