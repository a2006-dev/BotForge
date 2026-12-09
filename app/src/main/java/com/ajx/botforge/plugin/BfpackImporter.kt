package com.ajx.botforge.plugin

import com.ajx.botforge.data.Logger
import com.ajx.botforge.pkg.PackageManifestReader
import com.ajx.botforge.pkg.PackageSpec
import com.ajx.botforge.pkg.PermissionDecl
import com.ajx.botforge.pkg.ReadResult
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

object BfpackImporter {
    private val MAX_API: Int get() = PackageSpec.CURRENT_API

    private const val MAX_TOTAL_BYTES = 256L * 1024 * 1024

    private const val MAX_FILE_BYTES = 32L * 1024 * 1024

    data class Preview(
        val id: String,
        val name: String,
        val version: String,
        val api: Int,
        val author: String,
        val description: String,
        val commands: List<String>,
        val totalBytes: Long,
        val fileCount: Int,
        val blockReason: String? = null,
        val warnings: List<String> = emptyList(),
        val apiTools: List<String> = emptyList(),
        val uiActions: List<String> = emptyList(),
        val permissions: List<String> = emptyList(),
        val runtime: String = "android_sh"
    )

    fun preview(pack: File, targetRoot: File): Preview {
        val staging = File(targetRoot, ".staging_${System.currentTimeMillis()}")
        try {
            val stats = unzip(pack, staging)

            val read = PackageManifestReader.read(staging)
            val success = read as? ReadResult.Success
            if (success == null) {
                val reason = (read as? ReadResult.Failure)?.reason ?: "清单解析失败"
                return failed(reason)
            }
            val spec = success.spec

            if (spec.api > MAX_API) return failed(tooNewReason(spec.api))

            val warnings = ArrayList<String>(success.warnings)

            if (File(targetRoot, spec.id).exists()) {
                warnings.add("已存在同 id 的包（${spec.id}），继续安装会覆盖它。")
            }

            spec.commands.forEach { c ->
                if (!File(staging, c.entry).isFile) {
                    warnings.add("指令 /${c.command} 声明的入口 ${c.entry} 不在包里，运行时会失败。")
                }
            }
            spec.aiTools.forEach { t ->
                if (!File(staging, t.entry).isFile) {
                    warnings.add("AI 工具 ${t.name} 声明的入口 ${t.entry} 不在包里，运行时会失败。")
                }
            }
            spec.uiActions.forEach { a ->
                if (!File(staging, a.entry).isFile) {
                    warnings.add("面板动作 ${a.id} 声明的入口 ${a.entry} 不在包里，运行时会失败。")
                }
            }

            return Preview(
                id = spec.id,
                name = spec.name,
                version = spec.version,
                api = spec.api,
                author = spec.author,
                description = spec.description,
                commands = spec.commands.map { it.command },
                totalBytes = stats.first,
                fileCount = stats.second,
                blockReason = null,
                warnings = warnings,
                apiTools = spec.aiTools.map { it.name },
                uiActions = spec.uiActions.map { it.id },
                permissions = readablePermissions(spec.permissions),
                runtime = runtimeLabel(spec.runtime)
            )
        } finally {
            runCatching { staging.deleteRecursively() }
        }
    }

    fun commit(pack: File, targetRoot: File, expectedId: String): String? {
        val staging = File(targetRoot, ".staging_${System.currentTimeMillis()}")
        try {
            unzip(pack, staging)

            val read = PackageManifestReader.read(staging)
            val success = read as? ReadResult.Success
            if (success == null) {
                return (read as? ReadResult.Failure)?.reason ?: "清单解析失败"
            }
            val spec = success.spec

            if (spec.api > MAX_API) return tooNewReason(spec.api)

            if (spec.id != expectedId) {
                return "包内容已变化（期望 $expectedId，实际 ${spec.id}），请重新选择文件。"
            }

            if (!isSafePackageId(spec.id)) {
                return "包 id 非法（${spec.id}）：不能包含路径分隔符或 .."
            }

            runCatching { success.warnings.forEach { Logger.w("Bfpack", it) } }

            val dest = File(targetRoot, spec.id)
            if (dest.exists()) {
                val backup = File(targetRoot, ".backup_${spec.id}")
                runCatching { backup.deleteRecursively() }
                if (!dest.renameTo(backup)) {
                    return "无法替换已安装的包（可能是文件被占用），请重启 App 后重试。"
                }
                if (!staging.renameTo(dest)) {
                    backup.renameTo(dest)
                    return "写入失败，已回滚到原版本。"
                }
                backup.deleteRecursively()
            } else {
                if (!staging.renameTo(dest)) {
                    return "写入失败，请检查存储空间。"
                }
            }
            Logger.i("Bfpack", "已安装 ${spec.id} v${spec.version}（api ${spec.api}）")
            return null
        } finally {
            runCatching { staging.deleteRecursively() }
        }
    }

    fun uninstall(targetRoot: File, packageId: String): String? {
        if (!isSafePackageId(packageId)) {
            return "非法的包 id：$packageId"
        }
        val d = File(targetRoot, packageId)
        if (!d.exists()) return "没有找到这个包（$packageId）"
        if (!d.isDirectory) return "$packageId 不是一个目录"
        return if (d.deleteRecursively()) null else "删除失败，请检查权限"
    }

    private fun failed(reason: String) = Preview(
        id = "", name = "", version = "", api = 0, author = "", description = "",
        commands = emptyList(), totalBytes = 0, fileCount = 0,
        blockReason = reason
    )

    private fun tooNewReason(declared: Int): String =
        "这个包要求协议 v$declared，当前 App 只支持到 v$MAX_API。请更新 BotForge 后再装。"

    private fun readablePermissions(decls: List<PermissionDecl>): List<String> =
        decls.sortedByDescending { it.tag.risk }.map { d ->
            val base = "${d.tag.tag}（${riskLabel(d.tag.risk)}）"
            val reason = d.reason.trim()
            if (reason.isEmpty()) base else "$base：$reason"
        }

    private fun riskLabel(risk: Int): String = when (risk) {
        0 -> "无副作用"
        1 -> "低风险"
        2 -> "中风险"
        3 -> "高风险"
        else -> "风险等级 $risk"
    }

    private fun runtimeLabel(runtime: com.ajx.botforge.pkg.Runtime): String = when (runtime) {
        com.ajx.botforge.pkg.Runtime.ANDROID_SH -> "android_sh"
        com.ajx.botforge.pkg.Runtime.PROOT -> "proot"
    }

    private fun unzip(zipFile: File, destDir: File): Pair<Long, Int> {
        destDir.mkdirs()
        val destCanonical = destDir.canonicalFile
        var total = 0L
        var count = 0

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!isSafeEntryName(name)) {
                    throw SecurityException("包内包含非法路径：$name")
                }
                if (name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) {
                    entry = zis.nextEntry
                    continue
                }

                val out = File(destCanonical, name)
                if (!out.canonicalPath.startsWith(destCanonical.path + File.separator) &&
                    out.canonicalPath != destCanonical.path
                ) {
                    throw SecurityException("包内路径越界：$name")
                }

                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fos ->
                        val buf = ByteArray(8192)
                        var written = 0L
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            written += n
                            total += n
                            if (written > MAX_FILE_BYTES) {
                                throw IllegalStateException("包内单个文件超过 ${MAX_FILE_BYTES / 1024 / 1024}MB：$name")
                            }
                            if (total > MAX_TOTAL_BYTES) {
                                throw IllegalStateException("解压后总体积超过 ${MAX_TOTAL_BYTES / 1024 / 1024}MB")
                            }
                            fos.write(buf, 0, n)
                        }
                    }
                    count++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return total to count
    }

    private fun isSafePackageId(id: String): Boolean {
        if (id.isBlank()) return false
        if (id.contains('/') || id.contains('\\')) return false
        if (id.contains("..")) return false
        if (id.startsWith(".")) return false
        return true
    }

    private fun isSafeEntryName(name: String): Boolean {
        if (name.isBlank()) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name.length >= 2 && name[1] == ':') return false
        val parts = name.replace('\\', '/').split('/')
        return parts.none { it == ".." }
    }
}
