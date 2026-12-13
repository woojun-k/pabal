package com.polarishb.pabal.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

@AnalyzeClasses(packages = "com.polarishb.pabal", importOptions = ImportOption.DoNotIncludeTests.class)
class DependencyCycleTest {

    @ArchTest
    static final ArchRule packages_must_be_free_of_cycles = slices()
            .assignedFrom(new SliceAssignment() {
                @Override
                public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                    if (!javaClass.getPackageName().equals("com.polarishb.pabal")
                            && !javaClass.getPackageName().startsWith("com.polarishb.pabal.")) {
                        return SliceIdentifier.ignore();
                    }
                    return SliceIdentifier.of(javaClass.getPackageName());
                }

                @Override
                public String getDescription() {
                    return "production packages";
                }
            })
            .should().beFreeOfCycles();

    @ArchTest
    static final ArchRule classes_must_be_free_of_cycles = slices()
            .assignedFrom(new SliceAssignment() {
                @Override
                public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                    if (!javaClass.getPackageName().equals("com.polarishb.pabal")
                            && !javaClass.getPackageName().startsWith("com.polarishb.pabal.")) {
                        return SliceIdentifier.ignore();
                    }
                    return SliceIdentifier.of(javaClass.getName().split("\\$", 2)[0]);
                }

                @Override
                public String getDescription() {
                    return "production top-level classes";
                }
            })
            .should().beFreeOfCycles()
            .ignoreDependency(
                    "com.polarishb.pabal.persistence.jpa.UuidV7Generated",
                    "com.polarishb.pabal.persistence.jpa.UuidV7IdGenerator"
            )
            .because("Hibernate의 @IdGeneratorType은 애너테이션과 해당 애너테이션을 받는 생성기를 연결한다");
}
