package org.basadrito.app

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.nio.charset.StandardCharsets

/** Windows CNG protects data for the current Windows user via the JDK FFM API. */
internal object WindowsSecretProtection {
    private val linker = Linker.nativeLinker()
    private val ncrypt = SymbolLookup.libraryLookup("ncrypt.dll", Arena.global())
    private val kernel = SymbolLookup.libraryLookup("kernel32.dll", Arena.global())
    private val address = ValueLayout.ADDRESS
    private val int = ValueLayout.JAVA_INT
    private val create =
        linker.downcallHandle(
            ncrypt.find("NCryptCreateProtectionDescriptor").orElseThrow(),
            FunctionDescriptor.of(int, address, int, address),
        )
    private val close =
        linker.downcallHandle(
            ncrypt.find("NCryptCloseProtectionDescriptor").orElseThrow(),
            FunctionDescriptor.of(int, address),
        )
    private val protect =
        linker.downcallHandle(
            ncrypt.find("NCryptProtectSecret").orElseThrow(),
            FunctionDescriptor.of(
                int,
                address,
                int,
                address,
                int,
                address,
                address,
                address,
                address,
            ),
        )
    private val unprotect =
        linker.downcallHandle(
            ncrypt.find("NCryptUnprotectSecret").orElseThrow(),
            FunctionDescriptor.of(
                int,
                address,
                int,
                address,
                int,
                address,
                address,
                address,
                address,
            ),
        )
    private val localFree =
        linker.downcallHandle(
            kernel.find("LocalFree").orElseThrow(),
            FunctionDescriptor.of(address, address),
        )

    fun protect(bytes: ByteArray): ByteArray = transform(bytes, encrypt = true)

    fun unprotect(bytes: ByteArray): ByteArray = transform(bytes, encrypt = false)

    private fun transform(bytes: ByteArray, encrypt: Boolean): ByteArray {
        require(bytes.isNotEmpty() && bytes.size <= MAX_SIZE)
        Arena.ofConfined().use { arena ->
            val input =
                arena.allocate(bytes.size.toLong()).apply { copyFrom(MemorySegment.ofArray(bytes)) }
            val output = arena.allocate(address)
            val outputSize = arena.allocate(int)
            val descriptorSlot = arena.allocate(address)
            var descriptor = MemorySegment.NULL
            try {
                if (encrypt) {
                    val utf16 = "LOCAL=user\u0000".toByteArray(StandardCharsets.UTF_16LE)
                    val rule =
                        arena.allocate(utf16.size.toLong()).apply {
                            copyFrom(MemorySegment.ofArray(utf16))
                        }
                    checkStatus(create.invokeWithArguments(rule, 0, descriptorSlot) as Int)
                    descriptor = descriptorSlot.get(address, 0)
                }
                val fn = if (encrypt) protect else unprotect
                val first = if (encrypt) descriptor else MemorySegment.NULL
                checkStatus(
                    fn.invokeWithArguments(
                        first,
                        SILENT,
                        input,
                        bytes.size,
                        MemorySegment.NULL,
                        MemorySegment.NULL,
                        output,
                        outputSize,
                    ) as Int
                )
                val pointer = output.get(address, 0)
                val size = outputSize.get(int, 0)
                try {
                    check(pointer != MemorySegment.NULL && size in 1..MAX_SIZE)
                    val memory = pointer.reinterpret(size.toLong())
                    return memory.toArray(ValueLayout.JAVA_BYTE).also {
                        if (!encrypt) memory.fill(0)
                    }
                } finally {
                    if (pointer != MemorySegment.NULL)
                        check(localFree.invokeWithArguments(pointer) == MemorySegment.NULL)
                }
            } finally {
                input.fill(0)
                if (descriptor != MemorySegment.NULL)
                    checkStatus(close.invokeWithArguments(descriptor) as Int)
            }
        }
    }

    private fun checkStatus(status: Int) {
        check(status == 0) {
            "No se pudo proteger o recuperar la sesión de Windows (código $status)."
        }
    }

    private const val SILENT = 0x40
    private const val MAX_SIZE = 512 * 1024
}
