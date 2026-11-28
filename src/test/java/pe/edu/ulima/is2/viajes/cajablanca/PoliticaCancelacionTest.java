package pe.edu.ulima.is2.viajes.cajablanca;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pe.edu.ulima.is2.viajes.modelo.CategoriaCliente;
import pe.edu.ulima.is2.viajes.modelo.Cliente;
import pe.edu.ulima.is2.viajes.modelo.EstadoReserva;
import pe.edu.ulima.is2.viajes.modelo.PaqueteTuristico;
import pe.edu.ulima.is2.viajes.modelo.Reserva;
import pe.edu.ulima.is2.viajes.modelo.TipoDestino;
import pe.edu.ulima.is2.viajes.modelo.TipoDocumento;
import pe.edu.ulima.is2.viajes.servicio.PoliticaCancelacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PoliticaCancelacionTest {
    private static final LocalDate HOY = LocalDate.of(2026, 11, 27);

    @ParameterizedTest(name = "{0}")
    @MethodSource("caminos")
    void porcentajePorCamino(String caso, EstadoReserva estado, boolean seguro,
                              CategoriaCliente categoria, int diasAntes, int esperado) {
        var cliente = new Cliente(TipoDocumento.DNI, "12345678", "Ana Pérez",
                "ana@example.com", LocalDate.of(2000, 1, 1), categoria);
        var paquete = new PaqueteTuristico("PAQ", "Cusco", TipoDestino.NACIONAL,
                HOY.plusDays(diasAntes), 4, new BigDecimal("100.00"), 10);
        var reserva = new Reserva(cliente, paquete, 1, seguro,
                new BigDecimal("100.00"), HOY.minusDays(60));
        if (estado == EstadoReserva.CONFIRMADA) {
            reserva.confirmar("AUT-TEST");
        }
        assertEquals(estado, reserva.getEstado());
        assertEquals(esperado, new PoliticaCancelacion().porcentajeReembolso(reserva, HOY));
    }

    private static Stream<Arguments> caminos() {
        return Stream.of(
            Arguments.of("CB01 · 1 → 2 → 19", EstadoReserva.PENDIENTE, true, CategoriaCliente.VIP, 40, 0),
            Arguments.of("CB02 · 1 → 3 → 4 → 5 → 19", EstadoReserva.CONFIRMADA, true, CategoriaCliente.VIP, -1, 0),
            Arguments.of("CB03 · 1 → 3 → 4 → 6 → 7 → 19", EstadoReserva.CONFIRMADA, true, CategoriaCliente.REGULAR, 0, 100),
            Arguments.of("CB04 · 1 → 3 → 4 → 6 → 8 → 9 → 10 → 19", EstadoReserva.CONFIRMADA, false, CategoriaCliente.REGULAR, 30, 90),
            Arguments.of("CB05 · 1 → 3 → 4 → 6 → 8 → 9 → 11 → 12 → 13 → 19", EstadoReserva.CONFIRMADA, false, CategoriaCliente.VIP, 15, 75),
            Arguments.of("CB06 · 1 → 3 → 4 → 6 → 8 → 9 → 11 → 12 → 14 → 19", EstadoReserva.CONFIRMADA, false, CategoriaCliente.FRECUENTE, 29, 50),
            Arguments.of("CB07 · 1 → 3 → 4 → 6 → 8 → 9 → 11 → 15 → 16 → 17 → 19", EstadoReserva.CONFIRMADA, false, CategoriaCliente.FRECUENTE, 7, 25),
            Arguments.of("CB08 · 1 → 3 → 4 → 6 → 8 → 9 → 11 → 15 → 18 → 19", EstadoReserva.CONFIRMADA, false, CategoriaCliente.VIP, 6, 0),
            Arguments.of("CB09 · 1 → 3 → 4 → 6 → 8 → 9 → 11 → 15 → 16 → 18 → 19", EstadoReserva.CONFIRMADA, false, CategoriaCliente.REGULAR, 14, 0)
        );
    }
}
