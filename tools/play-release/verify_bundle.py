"""Check AAB 64-bit ELF alignment and bundled models; run jarsigner separately."""
import hashlib
from pathlib import Path
import struct
import sys
import zipfile


def verify(path):
    failures = []
    with zipfile.ZipFile(path) as bundle:
        names = bundle.namelist()
        assert "base/manifest/AndroidManifest.xml" in names
        assert any(n.upper().endswith((".RSA", ".EC", ".DSA")) for n in names)
        for name in names:
            if not name.endswith(".so"):
                continue
            data = bundle.read(name)
            assert data[:4] == b"\x7fELF", name
            if data[4] != 2:
                continue
            endian = "<" if data[5] == 1 else ">"
            phoff = struct.unpack_from(endian + "Q", data, 32)[0]
            phsize, phnum = struct.unpack_from(endian + "HH", data, 54)
            alignments = []
            for index in range(phnum):
                kind, _, offset, vaddr, _, _, _, alignment = struct.unpack_from(
                    endian + "IIQQQQQQ", data, phoff + index * phsize)
                if kind == 1:
                    alignments.append(alignment)
                    if alignment < 16384 or (vaddr - offset) % 16384:
                        failures.append(name)
            print(f"{name}: PT_LOAD alignments {alignments}")
        models = [n for n in names if n.endswith(".onnx")]
        print(f"Bundled ONNX models: {len(models)}")
        if path.name.startswith("app-"):
            assert models, "Missing phone models"
    assert not failures, f"16 KB ELF alignment failed: {sorted(set(failures))}"
    with path.open("rb") as source:
        print(f"{path}: SHA-256 {hashlib.file_digest(source, 'sha256').hexdigest()}")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit("Pass signed .aab paths")
    for argument in sys.argv[1:]:
        verify(Path(argument))
