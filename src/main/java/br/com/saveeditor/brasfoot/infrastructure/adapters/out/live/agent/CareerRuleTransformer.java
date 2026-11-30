package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import com.esotericsoftware.asm.ClassReader;
import com.esotericsoftware.asm.ClassVisitor;
import com.esotericsoftware.asm.ClassWriter;
import com.esotericsoftware.asm.Label;
import com.esotericsoftware.asm.MethodVisitor;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.HashMap;
import java.util.Map;

import static com.esotericsoftware.asm.Opcodes.*;

final class CareerRuleTransformer implements ClassFileTransformer {
    private static final String HOOKS = CareerRuleHooks.class.getName().replace('.', '/');
    private static final String PARTICIPANTS = SeasonCompetitionHooks.class.getName().replace('.', '/');
    private static final String PLAYER_CLUB = "(Lbest/F;Lbest/ah;)";
    final Map<String, Integer> patches = new HashMap<>();
    private final ClassLoader gameLoader;

    CareerRuleTransformer(ClassLoader gameLoader) { this.gameLoader = gameLoader; }

    @Override public byte[] transform(ClassLoader loader, String type, Class<?> redefined,
                                     ProtectionDomain domain, byte[] bytes) {
        if (loader != gameLoader || redefined == null) return null;
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_FRAMES) {
            @Override protected String getCommonSuperClass(String first, String second) {
                try {
                    Class<?> left = Class.forName(first.replace('/', '.'), false, gameLoader);
                    Class<?> right = Class.forName(second.replace('/', '.'), false, gameLoader);
                    if (left.isAssignableFrom(right)) return first;
                    if (right.isAssignableFrom(left)) return second;
                    if (left.isInterface() || right.isInterface()) return "java/lang/Object";
                    do {
                        left = left.getSuperclass();
                    } while (!left.isAssignableFrom(right));
                    return left.getName().replace('.', '/');
                } catch (ClassNotFoundException unsupported) {
                    throw new IllegalStateException("Classe do Brasfoot não encontrada ao preparar as regras", unsupported);
                }
            }
        };
        reader.accept(new ClassVisitor(ASM5, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                                                       String[] exceptions) {
                MethodVisitor original = super.visitMethod(access, name, descriptor, signature, exceptions);
                return patch(type, name, descriptor, original);
            }
        }, ClassReader.SKIP_FRAMES);
        return patches.containsKey(type) ? writer.toByteArray() : null;
    }

    private MethodVisitor patch(String type, String name, String descriptor, MethodVisitor original) {
        if (type.equals("best/F")) {
            if (name.equals("a") && descriptor.equals("(Lbest/ah;IZZZ)V")) return transfer(original, type, 5, false, RETURN);
            if (name.equals("q") && descriptor.equals("(Lbest/ah;)V")) return transfer(original, type, -1, false, RETURN);
        } else if (type.equals("best/l")) {
            if (name.equals("d") && descriptor.equals(PLAYER_CLUB + "Z")) return transfer(original, type, -1, false, IRETURN);
            if ((name.equals("a") || name.equals("b")) && descriptor.equals(PLAYER_CLUB + "I")
                    || name.equals("a") && descriptor.equals("(Lbest/F;Lbest/ah;I)I")) {
                return transfer(original, type, -1, false, IRETURN);
            }
            if (name.equals("a") && descriptor.equals("(Lbest/ah;[I)V")) return rosterRecruitment(original, type);
        } else if (type.equals("components/AiTransferMarket")) {
            if ((name.equals("buy") || name.equals("nativeAllowed"))
                    && descriptor.startsWith("(Lbest/F;Lbest/ah;Lbest/ah;") && descriptor.endsWith(")Z")) {
                return transfer(original, type, -1, true, IRETURN);
            }
        } else if (type.equals("best/ah") && name.equals("c") && descriptor.equals("(Lbest/at;I)V")) {
            return payment(original, type, false);
        } else if (type.equals("f/G")) {
            if (name.equals("V") && descriptor.equals("(Lbest/ah;)V")) return payment(original, type, true);
            if (name.equals("b") && descriptor.equals("(Lf/z;Ljava/util/ArrayList;IZIIIZ)V")) return fixture(original, type);
        } else if (type.equals("best/Z") && name.equals("ee") && descriptor.equals("()V")) {
            return leagueParticipants(original, type);
        } else if (type.equals("f/f") && descriptor.equals("(Lf/f;Ljava/util/ArrayList;[Z)V")) {
            if (name.equals("a")) return standardCupParticipants(original, type);
            if (name.equals("b")) return specialCupParticipants(original, type);
        }
        return original;
    }

    private MethodVisitor leagueParticipants(MethodVisitor original, String type) {
        return new MethodVisitor(ASM5, original) {
            @Override public void visitInsn(int opcode) {
                if (opcode == RETURN) {
                    super.visitVarInsn(ALOAD, 0);
                    super.visitMethodInsn(INVOKESTATIC, PARTICIPANTS, "afterLeaguePromotion", "(Ljava/lang/Object;)V", false);
                    recorded(type);
                }
                super.visitInsn(opcode);
            }
        };
    }

    private MethodVisitor standardCupParticipants(MethodVisitor original, String type) {
        return new MethodVisitor(ASM5, original) {
            @Override public void visitCode() {
                super.visitCode();
                super.visitVarInsn(ALOAD, 0);
                super.visitVarInsn(ALOAD, 2);
                super.visitVarInsn(ALOAD, 3);
                super.visitMethodInsn(INVOKESTATIC, PARTICIPANTS, "standardCupParticipants",
                        "(Ljava/lang/Object;Ljava/util/ArrayList;[Z)Ljava/util/ArrayList;", false);
                super.visitVarInsn(ASTORE, 2);
                recorded(type);
            }
        };
    }

    private MethodVisitor specialCupParticipants(MethodVisitor original, String type) {
        return new MethodVisitor(ASM5, original) {
            @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean iface) {
                super.visitMethodInsn(opcode, owner, name, descriptor, iface);
                if (!type.equals(owner) || !name.equals("Bh") || !descriptor.equals("()V")) return;
                // The native code has removed the 12 seeded clubs from the first-round candidates at this point.
                super.visitVarInsn(ALOAD, 0);
                super.visitVarInsn(ALOAD, 4);
                super.visitMethodInsn(INVOKESTATIC, PARTICIPANTS, "specialCupParticipants",
                        "(Ljava/lang/Object;Ljava/util/ArrayList;)Ljava/util/ArrayList;", false);
                super.visitVarInsn(ASTORE, 4);
                recorded(type);
            }
        };
    }

    private MethodVisitor transfer(MethodVisitor original, String type, int returnFlag, boolean pair, int opcode) {
        return new MethodVisitor(ASM5, original) {
            @Override public void visitCode() {
                super.visitCode();
                Label allowed = new Label();
                super.visitVarInsn(ALOAD, pair ? 1 : 0);
                super.visitVarInsn(ALOAD, pair ? 2 : 1);
                if (pair) {
                    super.visitMethodInsn(INVOKESTATIC, HOOKS, "blockClubs", "(Ljava/lang/Object;Ljava/lang/Object;)Z", false);
                } else {
                    if (returnFlag < 0) super.visitInsn(ICONST_0);
                    else super.visitVarInsn(ILOAD, returnFlag);
                    super.visitMethodInsn(INVOKESTATIC, HOOKS, "blockTransfer", "(Ljava/lang/Object;Ljava/lang/Object;Z)Z", false);
                }
                super.visitJumpInsn(IFEQ, allowed);
                if (opcode == IRETURN) super.visitInsn(ICONST_0);
                super.visitInsn(opcode);
                super.visitLabel(allowed);
                recorded(type);
            }
        };
    }

    private MethodVisitor rosterRecruitment(MethodVisitor original, String type) {
        return new MethodVisitor(ASM5, original) {
            @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean iface) {
                super.visitMethodInsn(opcode, owner, name, descriptor, iface);
                if (opcode == INVOKESTATIC && owner.equals(type) && name.equals("a")
                        && descriptor.equals("(Ljava/util/ArrayList;[I)Lbest/F;")) {
                    super.visitVarInsn(ALOAD, 0);
                    super.visitMethodInsn(INVOKESTATIC, HOOKS, "filterTransfer", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
                    super.visitTypeInsn(CHECKCAST, "best/F");
                    recorded(type);
                }
            }
        };
    }

    private MethodVisitor payment(MethodVisitor original, String type, boolean cup) {
        return new MethodVisitor(ASM5, original) {
            private boolean patched;

            @Override public void visitJumpInsn(int opcode, Label label) {
                if (!patched && opcode == IFLE) {
                    super.visitVarInsn(ALOAD, cup ? 0 : 1);
                    if (cup) {
                        super.visitMethodInsn(INVOKESTATIC, HOOKS, "roundPrize", "(ILjava/lang/Object;)I", false);
                        super.visitInsn(DUP);
                        super.visitVarInsn(ALOAD, 0);
                        super.visitInsn(SWAP);
                        super.visitFieldInsn(PUTFIELD, type, "aam", "I");
                    } else {
                        super.visitVarInsn(ILOAD, 2);
                        super.visitMethodInsn(INVOKESTATIC, HOOKS, "leaguePrize", "(ILjava/lang/Object;I)I", false);
                        super.visitInsn(DUP);
                        super.visitVarInsn(ISTORE, 3);
                    }
                    patched = true;
                    recorded(type);
                }
                super.visitJumpInsn(opcode, label);
            }
        };
    }

    private MethodVisitor fixture(MethodVisitor original, String type) {
        return new MethodVisitor(ASM5, original) {
            @Override public void visitVarInsn(int opcode, int index) {
                super.visitVarInsn(opcode, index);
                if (opcode == ILOAD && index == 4) {
                    super.visitVarInsn(ALOAD, 1);
                    super.visitVarInsn(ALOAD, 2);
                    super.visitMethodInsn(INVOKESTATIC, HOOKS, "finalLegs", "(ZLjava/lang/Object;Ljava/util/List;)Z", false);
                    recorded(type);
                }
            }
        };
    }

    private void recorded(String type) { patches.merge(type, 1, Integer::sum); }
}
