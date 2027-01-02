package xyz.janboerman.scalaloader.paper.service;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.entrypoint.classloader.ClassloaderBytecodeModifier;
import io.papermc.paper.plugin.entrypoint.classloader.PaperClassloaderBytecodeModifier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import xyz.janboerman.scalaloader.paper.transform.ScalaPluginClassLoaderBackwardCompatibler;

/**
 * Service used by Paper's PaperSimplePluginClassLoader, registered through Java's ServiceLoader API.
 */
@Deprecated(forRemoval = true) // TODO it seems this isn't loaded. Use bootstrap instead!
public final class ScalaLoaderClassloaderBytecodeModifier implements ClassloaderBytecodeModifier {

    private static final ClassloaderBytecodeModifier FALLBACK_MODIFIER = new PaperClassloaderBytecodeModifier();

    // TODO: remove debugging.
    {
        if (true) throw new RuntimeException("DEBUG!!!");
    }

    @Override
    public byte[] modify(PluginMeta pluginMeta, byte[] bytes) {
        // Apply ScalaLoader's bytecode modifications.
        bytes = modifyScalaLoader(bytes);

        // Apply Paper's own bytecode modifications.
        bytes = FALLBACK_MODIFIER.modify(pluginMeta, bytes);

        // Note that if other plugins registered a bytecode modifier, they won't be used here.
        // That is fine - we don't need other plugins to mess with our bytecode.

        return bytes;
    }

    private static byte[] modifyScalaLoader(byte[] classfileBytes) {
        ClassWriter classWriter = new ClassWriter(0);
        // No need to override the ClassWriter's getClassLoader method, I suppose.

        ClassVisitor classVisitor = new ScalaPluginClassLoaderBackwardCompatibler(classWriter);
        // possibly more classVisitors in the future.

        // Read the bytecode, transform it, return the new bytecode.
        ClassReader classReader = new ClassReader(classfileBytes);
        classReader.accept(classVisitor, 0);
        return classWriter.toByteArray();
    }
}
