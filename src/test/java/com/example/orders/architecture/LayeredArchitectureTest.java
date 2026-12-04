package com.example.orders.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

/**
 * Las reglas de la arquitectura en capas, comprobadas en cada {@code ./mvnw verify}.
 *
 * <p>Sin este test las capas son una costumbre: cualquiera puede inyectar el repository en el
 * controller y el código compila. Con él, el build falla y el mensaje dice qué clase se saltó
 * qué capa.</p>
 */
@AnalyzeClasses(packages = "com.example.orders", importOptions = ImportOption.DoNotIncludeTests.class)
class LayeredArchitectureTest {

    // ───────────────────────────── 1. quién puede usar a quién ─────────────────────────────

    @ArchTest
    static final ArchRule cada_capa_solo_usa_las_de_abajo = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Controller").definedBy("..controller..")
            .layer("Service").definedBy("..service..")
            .layer("Repository").definedBy("..repository..")
            .layer("Entity").definedBy("..entity..")
            .layer("Model").definedBy("..model..")
            .layer("Exception").definedBy("..exception..")
            .layer("Dto").definedBy("..dto..")
            .layer("Mapper").definedBy("..mapper..")
            .layer("Config").definedBy("..config..")

            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Config").mayNotBeAccessedByAnyLayer()
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller", "Config")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Mapper").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Entity").mayOnlyBeAccessedByLayers("Repository")
            .whereLayer("Model").mayOnlyBeAccessedByLayers("Service", "Mapper", "Repository")
            .whereLayer("Dto").mayOnlyBeAccessedByLayers("Controller", "Service", "Mapper", "Config")
            .whereLayer("Exception").mayOnlyBeAccessedByLayers("Model", "Service", "Controller", "Repository")
            .because("Controller → Service → Repository → Entity: ninguna capa se salta la siguiente ni llama hacia arriba");

    @ArchTest
    static final ArchRule el_controller_no_ve_ni_repository_ni_entity_ni_model = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAnyPackage("..repository..", "..entity..", "..model..")
            .because("el controller habla con el service y con DTOs; el resto está detrás del service");

    @ArchTest
    static final ArchRule el_controller_no_ve_las_implementaciones = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..service.impl..")
            .because("service.impl guarda las implementaciones de interfaces como NotificationService: detalles que el controller no necesita");

    // ───────────────────────── 2. la base de datos se puede cambiar ─────────────────────────

    @ArchTest
    static final ArchRule el_service_no_ve_la_implementacion_del_repository = noClasses()
            .that().resideInAPackage("..service..")
            .should().dependOnClassesThat().resideInAnyPackage("..repository.jpa..", "..entity..",
                    "org.springframework.data..", "jakarta.persistence..")
            .because("el service usa la interfaz OrderRepository; JPA es un detalle que se puede reemplazar");

    @ArchTest
    static final ArchRule el_contrato_del_repository_es_java_puro = classes()
            .that().resideInAPackage("..repository")
            .should().beInterfaces()
            .andShould().onlyDependOnClassesThat().resideInAnyPackage("java..", "..model..", "..repository")
            .because("la interfaz habla en términos del model: ninguna base de datos se cuela en el contrato");

    // ───────────────────────────── 3. el model es puro ─────────────────────────────

    @ArchTest
    static final ArchRule el_model_solo_conoce_java = classes()
            .that().resideInAPackage("..model..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "..model..", "..exception..")
            .because("las reglas de negocio no dependen de Spring, de JPA ni de la web");

    @ArchTest
    static final ArchRule las_excepciones_solo_conocen_java = classes()
            .that().resideInAPackage("..exception..")
            .should().onlyDependOnClassesThat().resideInAnyPackage("java..", "..exception..")
            .because("las lanza el model y las lee el controller: no pueden atar a ninguno de los dos");

    @ArchTest
    static final ArchRule el_model_no_tiene_setters = noMethods()
            .that().areDeclaredInClassesThat().resideInAPackage("..model..")
            .should().haveNameMatching("set[A-Z].*")
            .because("el estado de una orden solo cambia con confirm() o cancel(), que comprueban las reglas");

    // ───────────────────────────── 4. cada capa tiene su forma ─────────────────────────────

    @ArchTest
    static final ArchRule los_rest_controller_viven_en_controller = classes()
            .that().areAnnotatedWith(RestController.class)
            .should().resideInAPackage("..controller..")
            .andShould().haveSimpleNameEndingWith("Controller");

    @ArchTest
    static final ArchRule las_clases_de_service_son_service = classes()
            .that().resideInAPackage("..service")
            .and().areNotInterfaces()
            .should().beAnnotatedWith(Service.class)
            .because("OrderService es una clase sin interfaz (solo hay una forma de gestionar órdenes); "
                    + "las interfaces que sí tienen varias implementaciones, como NotificationService, van con la suya en service.impl");

    @ArchTest
    static final ArchRule las_implementaciones_son_service_y_terminan_en_impl = classes()
            .that().resideInAPackage("..service.impl..")
            .should().beAnnotatedWith(Service.class)
            .andShould().haveSimpleNameEndingWith("Impl");

    @ArchTest
    static final ArchRule spring_data_solo_en_repository_jpa = classes()
            .that().areAssignableTo(Repository.class)
            .should().resideInAPackage("..repository.jpa..")
            .because("las interfaces de Spring Data son la implementación JPA, no el contrato que usa el service");

    @ArchTest
    static final ArchRule las_entity_son_tablas_jpa = classes()
            .that().resideInAPackage("..entity..")
            .should().beAnnotatedWith(Entity.class)
            .orShould().beAnnotatedWith(Embeddable.class);

    @ArchTest
    static final ArchRule jpa_solo_en_entity_y_repository = noClasses()
            .that().resideOutsideOfPackages("..entity..", "..repository..")
            .should().dependOnClassesThat().resideInAPackage("jakarta.persistence..")
            .because("las anotaciones de JPA describen tablas: fuera de entity no pintan nada");

    @ArchTest
    static final ArchRule los_dto_son_records = classes()
            .that().resideInAPackage("..dto..")
            .should().beAssignableTo(Record.class)
            .because("un DTO solo transporta datos: inmutable y sin lógica");

    // ───────────────────────────── 5. buenas prácticas de Spring ─────────────────────────────

    @ArchTest
    static final ArchRule transacciones_solo_en_service_clases = noClasses()
            .that().resideOutsideOfPackage("..service..")
            .should().beAnnotatedWith(Transactional.class)
            .because("la transacción empieza y termina en el service, que es quien sabe qué es 'una operación'");

    @ArchTest
    static final ArchRule transacciones_solo_en_service_metodos = noMethods()
            .that().areDeclaredInClassesThat().resideOutsideOfPackage("..service..")
            .should().beAnnotatedWith(Transactional.class)
            .because("la transacción empieza y termina en el service, que es quien sabe qué es 'una operación'");

    @ArchTest
    static final ArchRule sin_inyeccion_por_campo = NO_CLASSES_SHOULD_USE_FIELD_INJECTION
            .because("con inyección por constructor las dependencias son obligatorias y los tests no necesitan Spring");

    // ───────────────────────────── 6. errores de persistencia ─────────────────────────────

    @ArchTest
    static final ArchRule las_excepciones_de_persistencia_no_suben_de_repository = noClasses()
            .that().resideInAnyPackage("..controller..", "..service..")
            .should().dependOnClassesThat().resideInAPackage("org.springframework.dao..")
            .because("las excepciones de persistencia se traducen en repository.jpa a excepciones propias (exception)");
}
