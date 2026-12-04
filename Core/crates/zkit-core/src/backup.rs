use crate::{Error, Result};
use sha2::{Digest, Sha256};
use std::{
    collections::HashSet,
    fs::{self, File},
    io::{self, Read, Write},
    path::{Component, Path, PathBuf},
};
use zip::{ZipArchive, write::SimpleFileOptions};

pub fn sha256_hex(bytes: &[u8]) -> String {
    hex::encode(Sha256::digest(bytes))
}

pub fn sha256_file(path: &Path) -> Result<String> {
    let mut file = File::open(path)?;
    let mut hash = Sha256::new();
    let mut buffer = [0u8; 64 * 1024];
    loop {
        let count = file.read(&mut buffer)?;
        if count == 0 {
            break;
        }
        hash.update(&buffer[..count]);
    }
    Ok(hex::encode(hash.finalize()))
}

/// 安全解压 ZIP。所有条目必须位于目标目录内，且禁止符号链接、设备文件和超限压缩比。
pub fn restore_zip(archive: &Path, target: &Path, max_bytes: u64) -> Result<()> {
    let file = File::open(archive)?;
    let mut zip = ZipArchive::new(file)?;
    let mut entries = HashSet::new();
    let mut written = 0u64;
    for index in 0..zip.len() {
        let entry = zip.by_index(index)?;
        let relative = entry
            .enclosed_name()
            .ok_or_else(|| Error::InvalidInput("备份中包含非法路径".into()))?;
        if entry.is_symlink() {
            return Err(Error::InvalidInput("备份中不允许符号链接".into()));
        }
        let mut destination = PathBuf::new();
        for component in relative.components() {
            match component {
                Component::Normal(part) => destination.push(part),
                _ => return Err(Error::InvalidInput("备份路径越界".into())),
            }
        }
        if destination.as_os_str().is_empty() {
            continue;
        }
        if !entries.insert(destination.clone()) {
            return Err(Error::InvalidInput("备份包含重复路径".into()));
        }
        if entry.is_dir() {
            fs::create_dir_all(target.join(&destination))?;
            continue;
        }
        let output = target.join(&destination);
        if let Some(parent) = output.parent() {
            fs::create_dir_all(parent)?;
        }
        let mut source = entry;
        let mut dest = File::create(&output)?;
        let mut buffer = [0u8; 64 * 1024];
        loop {
            let count = source.read(&mut buffer)?;
            if count == 0 {
                break;
            }
            written = written
                .checked_add(count as u64)
                .ok_or_else(|| Error::InvalidInput("备份体积超限".into()))?;
            if written > max_bytes {
                let _ = fs::remove_file(&output);
                return Err(Error::InvalidInput("备份解压体积超过限制".into()));
            }
            dest.write_all(&buffer[..count])?;
        }
    }
    Ok(())
}

/// 将目录或单个文件打包为 ZIP，供上传前由宿主应用构造。
pub fn create_zip(source: &Path, destination: &Path, include_root: bool) -> Result<()> {
    let mut writer = zip::ZipWriter::new(File::create(destination)?);
    if source.is_file() {
        write_entry(
            &mut writer,
            source,
            Path::new(source.file_name().unwrap_or_default()),
        )?;
    } else {
        for item in walk(source, source)? {
            let relative = item.strip_prefix(source).unwrap();
            let name = if include_root {
                source
                    .file_name()
                    .map(Path::new)
                    .unwrap_or(Path::new(""))
                    .join(relative)
            } else {
                relative.to_path_buf()
            };
            write_entry(&mut writer, &item, &name)?;
        }
    }
    writer.finish()?;
    Ok(())
}

fn write_entry<W: Write + io::Seek>(
    writer: &mut zip::ZipWriter<W>,
    path: &Path,
    name: &Path,
) -> Result<()> {
    let name = name.to_string_lossy().replace('\\', "/");
    if path.is_dir() {
        writer.add_directory(name, SimpleFileOptions::default())?;
    } else {
        writer.start_file(
            name,
            SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated),
        )?;
        io::copy(&mut File::open(path)?, writer)?;
    }
    Ok(())
}

fn walk(root: &Path, current: &Path) -> Result<Vec<PathBuf>> {
    let mut result = Vec::new();
    for entry in fs::read_dir(current)? {
        let entry = entry?;
        let ty = entry.file_type()?;
        if ty.is_symlink() {
            return Err(Error::InvalidInput("备份源不允许符号链接".into()));
        }
        result.push(entry.path());
        if ty.is_dir() {
            result.extend(walk(root, &entry.path())?);
        }
    }
    result.sort();
    let _ = root;
    Ok(result)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rejects_zip_slip() {
        let dir = tempfile::tempdir().unwrap();
        let archive = dir.path().join("bad.zip");
        let mut writer = zip::ZipWriter::new(File::create(&archive).unwrap());
        writer
            .start_file("../escape.txt", SimpleFileOptions::default())
            .unwrap();
        writer.write_all(b"bad").unwrap();
        writer.finish().unwrap();
        let out = dir.path().join("out");
        assert!(restore_zip(&archive, &out, 1024).is_err());
        assert!(!dir.path().join("escape.txt").exists());
    }

    #[test]
    fn rejects_oversized_unzip() {
        let dir = tempfile::tempdir().unwrap();
        let archive = dir.path().join("large.zip");
        let mut writer = zip::ZipWriter::new(File::create(&archive).unwrap());
        writer
            .start_file("large.txt", SimpleFileOptions::default())
            .unwrap();
        writer.write_all(&[1u8; 2048]).unwrap();
        writer.finish().unwrap();
        assert!(restore_zip(&archive, &dir.path().join("out"), 1024).is_err());
    }

    #[test]
    fn zip_round_trip() {
        let dir = tempfile::tempdir().unwrap();
        let source = dir.path().join("source");
        fs::create_dir(&source).unwrap();
        fs::write(source.join("settings.json"), b"{\"theme\":\"dark\"}").unwrap();
        let archive = dir.path().join("backup.zip");
        create_zip(&source, &archive, true).unwrap();
        let out = dir.path().join("out");
        restore_zip(&archive, &out, 1024 * 1024).unwrap();
        assert_eq!(
            fs::read(out.join("source/settings.json")).unwrap(),
            b"{\"theme\":\"dark\"}"
        );
    }
}
