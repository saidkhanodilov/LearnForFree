#include <cstdio>
#include <fstream>
#include <iostream>
#include <string>

#include "../src/inspector.hpp"

namespace {
int failures = 0;

void check(bool ok, const std::string& name) {
    std::cout << (ok ? "  ok   " : "  FAIL ") << name << '\n';
    if (!ok) ++failures;
}

std::string u32(std::uint32_t v) {
    return {char(v >> 24), char(v >> 16), char(v >> 8), char(v)};
}

std::string box(const std::string& type, const std::string& payload) {
    return u32(static_cast<std::uint32_t>(8 + payload.size())) + type + payload;
}

// Minimal MP4: ftyp + mdat + moov{mvhd v0}, moov placed at the end like
// most non-"faststart" encoders do.
std::string fakeMp4(std::uint32_t timescale, std::uint32_t duration) {
    std::string mvhd = std::string(1, '\0') + std::string(3, '\0') + u32(0) + u32(0) + u32(timescale) +
                       u32(duration) + std::string(80, '\0');
    return box("ftyp", "isom" + u32(512) + "isomiso2mp41") + box("mdat", std::string(1000, 'x')) +
           box("moov", box("mvhd", mvhd));
}
}  // namespace

int main() {
    using lff::Category;
    using lff::sniff;

    check(sniff("%PDF-1.7\n...").type == "pdf", "pdf magic");
    check(sniff("\x89PNG\r\n\x1a\n....").category == Category::Image, "png magic");
    check(sniff(std::string("\xFF\xD8\xFF\xE0", 4)).type == "jpeg", "jpeg magic");
    check(sniff("MZ\x90\x00 rest").category == Category::Executable, "windows exe rejected");
    check(sniff("\x7f" "ELF....").category == Category::Executable, "elf rejected");
    check(sniff("#!/bin/sh\nrm -rf /").category == Category::Executable, "shell script rejected");
    check(sniff(std::string("\0\0\0\x18" "ftypqt  ", 12)).type == "mov", "quicktime brand");
    check(sniff(std::string("\0\0\0\x18" "ftypisom", 12)).type == "mp4", "mp4 brand");
    check(sniff("\x1A\x45\xDF\xA3....webm").type == "webm", "webm doctype");
    check(sniff(std::string("PK\x03\x04", 4) + "rest").category == Category::Archive, "zip/docx");
    check(sniff("# Title\n\nSome *markdown* text, привет.\n").category == Category::Text, "utf-8 text");
    check(sniff(std::string("abc\0def", 7)).category == Category::Unknown, "binary is not text");

    const std::string path = "lff_test_video.mp4";
    {
        std::ofstream out(path, std::ios::binary);
        out << fakeMp4(1000, 754500);  // 754.5 s
    }
    const auto r = lff::inspectFile(path);
    check(r.type == "mp4", "file inspected as mp4");
    check(r.durationSeconds && *r.durationSeconds > 754.4 && *r.durationSeconds < 754.6, "mp4 duration");
    check(lff::toJson(r).find("\"durationSeconds\":754.500") != std::string::npos, "json output");
    std::remove(path.c_str());

    std::cout << (failures ? "FAILED\n" : "all native tests passed\n");
    return failures ? 1 : 0;
}
