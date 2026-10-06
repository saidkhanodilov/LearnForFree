// Usage: lff-inspect <file>
// Prints one line of JSON describing the file, exit code 0.
// On error prints {"error": "..."} to stdout and exits with 1 or 2.
#include <exception>
#include <iostream>

#include "inspector.hpp"

int main(int argc, char** argv) {
    if (argc != 2) {
        std::cout << "{\"error\":\"usage: lff-inspect <file>\"}\n";
        return 2;
    }
    try {
        std::cout << lff::toJson(lff::inspectFile(argv[1])) << '\n';
        return 0;
    } catch (const std::exception&) {
        std::cout << "{\"error\":\"cannot read file\"}\n";
        return 1;
    }
}
