package xyz.janboerman.scalaloader.paper.transform;

import io.papermc.paper.plugin.entrypoint.classloader.PaperPluginClassLoader;
import io.papermc.paper.plugin.provider.configuration.PaperPluginMeta;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;
import xyz.janboerman.scalaloader.bytecode.AsmConstants;

import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarFile;
import java.util.logging.Logger;

import static org.objectweb.asm.Opcodes.POP;

/**
 * Bytecode transformer which transforms ScalaLoader's own Paper-based ScalaPluginClassLoader.
 * <p>
 * It removes the {@code List<Path>} argument for the super constructor call, in case this parameter is absent..
 * This parameter was introduced in Paper version 26.4.1.
 *
 * @implNote This one is registered through Paper's bytecode modifier service
 * (thank god this existed already since the beginning of the paper-plugins update).
 */
// TODO: update javadocs, because we are going to use the Bootstrap instead.
public class ScalaPluginClassLoaderBackwardCompatibler extends ClassVisitor {

    private static final Class[] OLD_CONSTRUCTOR_PARAMETERS = new Class[] {
            Logger.class,
            Path.class,
            JarFile.class,
            PaperPluginMeta.class,
            ClassLoader.class,
            URLClassLoader.class,
    };
    private static final Class[] NEW_CONSTRUCTOR_PARAMETERS; static {
        NEW_CONSTRUCTOR_PARAMETERS = new Class[OLD_CONSTRUCTOR_PARAMETERS.length + 1];
        System.arraycopy(OLD_CONSTRUCTOR_PARAMETERS, 0, NEW_CONSTRUCTOR_PARAMETERS, 0, OLD_CONSTRUCTOR_PARAMETERS.length);
        NEW_CONSTRUCTOR_PARAMETERS[NEW_CONSTRUCTOR_PARAMETERS.length - 1] = List.class;
    }

    private static final String NEW_PAPER_PLUGIN_CLASSLOADER_CONSTRUCTOR_DISCRIPTOR = Type.getMethodDescriptor(Type.VOID_TYPE,
            Arrays.stream(NEW_CONSTRUCTOR_PARAMETERS)
                    .map(Type::getType)
                    .toArray(Type[]::new));
    private static final String OLD_PAPER_PLUGIN_CLASSLOADER_CONSTRUCTOR_DESCRIPTOR = Type.getMethodDescriptor(Type.VOID_TYPE,
            Arrays.stream(OLD_CONSTRUCTOR_PARAMETERS)
                    .map(Type::getType)
                    .toArray(Type[]::new));

    private static final boolean NEEDS_BACKWARDS_MIGRATION = paperPluginClassLoaderHasOldConstructor();
    private static final String PAPER_PLUGIN_CLASSLOADER_NAME = Type.getInternalName(PaperPluginClassLoader.class);

    public ScalaPluginClassLoaderBackwardCompatibler(ClassVisitor parent) {
        super(AsmConstants.ASM_API, parent);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        if (!NEEDS_BACKWARDS_MIGRATION) {
            return super.visitMethod(access, name, descriptor, signature, exceptions);
        } else {
            return new MethodVisitor(AsmConstants.ASM_API, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                @Override
                public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                    // Method call is call to PaperPluginClassLoader#<init> - transformation is required.
                    if (PAPER_PLUGIN_CLASSLOADER_NAME.equals(owner) && "<init>".equals(name)) {
                        // Check that constructor signature is as expected.
                        if (NEW_PAPER_PLUGIN_CLASSLOADER_CONSTRUCTOR_DISCRIPTOR.equals(descriptor)) {
                            // Pop the List<Path> argument.
                            super.visitInsn(POP);
                            // Invoke the old constructor.
                            super.visitMethodInsn(opcode, owner, name, OLD_PAPER_PLUGIN_CLASSLOADER_CONSTRUCTOR_DESCRIPTOR, isInterface);
                        }
                        // Unexpected constructor signature.
                        else {
                            throw new RuntimeException("Unexpected PaperPluginClassLoader constructor call. ScalaLoader needs updating. Expected modern constructor descriptor: " + NEW_PAPER_PLUGIN_CLASSLOADER_CONSTRUCTOR_DISCRIPTOR + ", actual modern constructor descriptor: " + descriptor);
                        }
                    }

                    // Method call is not a call to PaperPluginClassLoader#<init> - don't transform any code.
                    else {
                        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                    }
                }
            };
        }
    }

    private static boolean paperPluginClassLoaderHasOldConstructor() {
        try {
            PaperPluginClassLoader.class.getConstructor(OLD_CONSTRUCTOR_PARAMETERS);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

}
