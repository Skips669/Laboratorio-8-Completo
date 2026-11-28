package pe.edu.ulima.is2.viajes.cajanegra;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pe.edu.ulima.is2.viajes.modelo.CategoriaCliente;
import pe.edu.ulima.is2.viajes.modelo.Cliente;
import pe.edu.ulima.is2.viajes.modelo.TipoDocumento;
import pe.edu.ulima.is2.viajes.repositorio.ClienteRepositoryEnMemoria;
import pe.edu.ulima.is2.viajes.servicio.RegistroClienteService;
import pe.edu.ulima.is2.viajes.servicio.ValidacionException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RegistrarClienteTest {
    private static final Clock RELOJ =
            Clock.fixed(Instant.parse("2026-11-27T17:00:00Z"), ZoneId.of("America/Lima"));

    private record Caso(String tipo, String numero, String nombres, String email, String fecha) {
        Cliente registrarCon(RegistroClienteService servicio) {
            return servicio.registrar(tipo, numero, nombres, email, fecha);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validos")
    void guardaClienteNormalizado(String id, String tipo, String numero, String nombres,
                                  String email, String fecha, String previo) {
        var repo = repositorio(previo);
        int conteoInicial = repo.listar().size();
        var servicio = new RegistroClienteService(repo, RELOJ);
        var resultado = new Caso(tipo, numero, nombres, email, fecha).registrarCon(servicio);
        var tipoEsperado = TipoDocumento.valueOf(tipo.trim().toUpperCase(Locale.ROOT));
        var numeroEsperado = tipoEsperado == TipoDocumento.PASAPORTE
                ? numero.trim().toUpperCase(Locale.ROOT) : numero.trim();

        assertAll(
                () -> assertEquals(tipoEsperado, resultado.getTipoDocumento()),
                () -> assertEquals(numeroEsperado, resultado.getNumeroDocumento()),
                () -> assertEquals(nombres.trim(), resultado.getNombres()),
                () -> assertEquals(email.trim().toLowerCase(Locale.ROOT), resultado.getEmail()),
                () -> assertEquals(LocalDate.parse(fecha), resultado.getFechaNacimiento()),
                () -> assertEquals(CategoriaCliente.REGULAR, resultado.getCategoria()),
                () -> assertEquals(conteoInicial + 1, repo.listar().size()),
                () -> assertSame(resultado, repo.buscarPorDocumento(tipoEsperado, numeroEsperado).orElseThrow()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidos")
    void rechazaSinGuardar(String id, String tipo, String numero, String nombres, String email,
                            String fecha, String previo, String campo) {
        comprobarRechazo(new Caso(tipo, numero, nombres, email, fecha), previo, campo);
    }

    private void comprobarRechazo(Caso entrada, String previo, String campo) {
        var repo = repositorio(previo);
        var antes = repo.listar();
        var servicio = new RegistroClienteService(repo, RELOJ);
        assertAll(
                () -> assertEquals(campo, assertThrows(ValidacionException.class,
                        () -> entrada.registrarCon(servicio)).getCampo()),
                () -> assertEquals(antes, repo.listar(), "El repositorio debe permanecer intacto"));
    }

    private ClienteRepositoryEnMemoria repositorio(String previo) {
        var repo = new ClienteRepositoryEnMemoria();
        if (!previo.isEmpty()) {
            String[] clave = previo.split(":", 2);
            repo.guardar(new Cliente(TipoDocumento.valueOf(clave[0]), clave[1],
                    "Cliente Previo", "previo@example.com", LocalDate.of(1990, 1, 1),
                    CategoriaCliente.REGULAR));
        }
        return repo;
    }

    @Test
    @Tag("defecto")
    @DisplayName("CN16 · DEF-01 · pasaporteDuplicadoConOtraCapitalizacion")
    void pasaporteDuplicadoConOtraCapitalizacion() {
        Caso entrada = new Caso("PASAPORTE", "abc123", "María Núñez", "maria@example.com", "2000-05-20");
        comprobarRechazo(entrada, "PASAPORTE:ABC123", "numeroDocumento");
    }

    @Test
    @Tag("defecto")
    @DisplayName("CN26 · DEF-02 · fechaConAnioFueraDelFormato")
    void fechaConAnioFueraDelFormato() {
        Caso entrada = new Caso("DNI", "12345678", "María Núñez", "maria@example.com", "-0001-01-01");
        comprobarRechazo(entrada, "", "fechaNacimiento");
    }

    private static Stream<Arguments> validos() {
        return Stream.of(
            Arguments.of("CN01 · V1,V3,V5–V8", " dni ", " 12345678 ", " Al ", " AL@MAIL.COM ", "2008-11-27", ""),
            Arguments.of("CN02 · V2,V4–V8", "pAsApOrTe", " ab12cd ", "María Núñez", "maria@sub.example.com", "2008-11-26", ""),
            Arguments.of("CN03 · V2,V4–V8", "PASAPORTE", "AB12CD34ef56", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "maria@example.com", "2000-02-29", ""),
            Arguments.of("CN04 · V2,V4–V8", "PASAPORTE", "12345678", "María Núñez", "maria@example.com", "2000-05-20", "DNI:12345678")
        );
    }

    private static Stream<Arguments> invalidos() {
        return Stream.of(
            Arguments.of("CN05 · NV1", " ", "12345678", "María Núñez", "maria@example.com", "2000-05-20", "", "tipoDocumento"),
            Arguments.of("CN06 · NV2", "CE", "12345678", "María Núñez", "maria@example.com", "2000-05-20", "", "tipoDocumento"),
            Arguments.of("CN07 · NV3", "DNI", " ", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN08 · NV4", "DNI", "1234567", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN09 · NV5", "DNI", "123456789", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN10 · NV6", "DNI", "1234567A", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN11 · NV7", "PASAPORTE", "AB123", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN12 · NV8", "PASAPORTE", "A123456789012", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN13 · NV9", "PASAPORTE", "AB12Ñ3", "María Núñez", "maria@example.com", "2000-05-20", "", "numeroDocumento"),
            Arguments.of("CN14 · NV10", "DNI", "12345678", "María Núñez", "maria@example.com", "2000-05-20", "DNI:12345678", "numeroDocumento"),
            Arguments.of("CN15 · NV10", "PASAPORTE", "ABC123", "María Núñez", "maria@example.com", "2000-05-20", "PASAPORTE:ABC123", "numeroDocumento"),
            Arguments.of("CN17 · NV11", "DNI", "12345678", " ", "maria@example.com", "2000-05-20", "", "nombres"),
            Arguments.of("CN18 · NV12", "DNI", "12345678", "A", "maria@example.com", "2000-05-20", "", "nombres"),
            Arguments.of("CN19 · NV13", "DNI", "12345678", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "maria@example.com", "2000-05-20", "", "nombres"),
            Arguments.of("CN20 · NV14", "DNI", "12345678", "María3", "maria@example.com", "2000-05-20", "", "nombres"),
            Arguments.of("CN21 · NV15", "DNI", "12345678", "María Núñez", " ", "2000-05-20", "", "email"),
            Arguments.of("CN22 · NV16", "DNI", "12345678", "María Núñez", "maria.example.com", "2000-05-20", "", "email"),
            Arguments.of("CN23 · NV16", "DNI", "12345678", "María Núñez", "maria@example", "2000-05-20", "", "email"),
            Arguments.of("CN24 · NV17", "DNI", "12345678", "María Núñez", "maria@example.com", " ", "", "fechaNacimiento"),
            Arguments.of("CN25 · NV18", "DNI", "12345678", "María Núñez", "maria@example.com", "27/11/2008", "", "fechaNacimiento"),
            Arguments.of("CN27 · NV19", "DNI", "12345678", "María Núñez", "maria@example.com", "2000-02-30", "", "fechaNacimiento"),
            Arguments.of("CN28 · NV20", "DNI", "12345678", "María Núñez", "maria@example.com", "2008-11-28", "", "fechaNacimiento")
        );
    }
}
