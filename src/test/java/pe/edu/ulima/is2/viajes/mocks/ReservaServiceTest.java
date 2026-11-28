package pe.edu.ulima.is2.viajes.mocks;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.edu.ulima.is2.viajes.integracion.Notificador;
import pe.edu.ulima.is2.viajes.integracion.PasarelaPago;
import pe.edu.ulima.is2.viajes.integracion.ResultadoPago;
import pe.edu.ulima.is2.viajes.modelo.CategoriaCliente;
import pe.edu.ulima.is2.viajes.modelo.Cliente;
import pe.edu.ulima.is2.viajes.modelo.EstadoReserva;
import pe.edu.ulima.is2.viajes.modelo.PaqueteTuristico;
import pe.edu.ulima.is2.viajes.modelo.Reserva;
import pe.edu.ulima.is2.viajes.modelo.TipoDestino;
import pe.edu.ulima.is2.viajes.modelo.TipoDocumento;
import pe.edu.ulima.is2.viajes.repositorio.ClienteRepository;
import pe.edu.ulima.is2.viajes.repositorio.PaqueteRepository;
import pe.edu.ulima.is2.viajes.repositorio.ReservaRepository;
import pe.edu.ulima.is2.viajes.servicio.CalculadoraPrecio;
import pe.edu.ulima.is2.viajes.servicio.PagoRechazadoException;
import pe.edu.ulima.is2.viajes.servicio.PoliticaCancelacion;
import pe.edu.ulima.is2.viajes.servicio.ReservaException;
import pe.edu.ulima.is2.viajes.servicio.ReservaService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de ReservaService aislando TODAS sus dependencias con stubs de Mockito (Parte C).
 * El caso MK01 es un ejemplo resuelto: úselo como modelo para el resto.
 *
 * Solo se programan respuestas (when/thenReturn, thenAnswer, thenThrow, doThrow) y se verifica el
 * RESULTADO observable: valor devuelto, excepción lanzada y estado de los objetos.
 */
@ExtendWith(MockitoExtension.class)
class ReservaServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 27);
    private static final String TARJETA = "4111111111111111";
    private static final BigDecimal MONTO = new BigDecimal("2813.00");
    private static final BigDecimal REEMBOLSO_25 = new BigDecimal("703.25");

    @Mock private ClienteRepository clienteRepository;
    @Mock private PaqueteRepository paqueteRepository;
    @Mock private ReservaRepository reservaRepository;
    @Mock private CalculadoraPrecio calculadoraPrecio;
    @Mock private PoliticaCancelacion politicaCancelacion;
    @Mock private PasarelaPago pasarelaPago;
    @Mock private Notificador notificador;

    private ReservaService service;
    private Cliente cliente;
    private PaqueteTuristico paquete;

    @BeforeEach
    void setUp() {
        Clock reloj = Clock.fixed(HOY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new ReservaService(clienteRepository, paqueteRepository, reservaRepository, calculadoraPrecio,
                politicaCancelacion, pasarelaPago, notificador, reloj);
        cliente = new Cliente(TipoDocumento.DNI, "45678912", "Ana Torres", "ana@correo.pe",
                LocalDate.of(1990, 5, 12), CategoriaCliente.FRECUENTE);
        paquete = new PaqueteTuristico("CUS-01", "Cusco", TipoDestino.NACIONAL, HOY.plusDays(40), 4,
                new BigDecimal("1450.00"), 10);
    }

    @Test
    @DisplayName("MK01 - La reserva exitosa usa el monto calculado y descuenta cupos")
    void reservaExitosa() {
        AtomicInteger cuposPersistidos = new AtomicInteger(10);
        simularPersistenciaDeCupos(cuposPersistidos);
        // Arrange: se programa (stubbing) la respuesta de cada dependencia
        when(clienteRepository.buscarPorDocumento(TipoDocumento.DNI, "45678912")).thenReturn(Optional.of(cliente));
        when(paqueteRepository.buscarPorCodigo("CUS-01")).thenReturn(Optional.of(paquete));
        when(calculadoraPrecio.calcular(paquete, 2, CategoriaCliente.FRECUENTE, false))
                .thenReturn(new BigDecimal("2813.00"));
        when(pasarelaPago.cobrar("4111111111111111", new BigDecimal("2813.00")))
                .thenReturn(ResultadoPago.aprobado("AUT123"));
        when(reservaRepository.guardar(any(Reserva.class))).thenAnswer(inv -> {
            Reserva guardada = inv.getArgument(0);   // el stub simula que la BD asigna el id
            guardada.setId(1L);
            return guardada;
        });

        // Act
        Reserva reserva = service.reservar(TipoDocumento.DNI, "45678912", "CUS-01", 2, false, "4111111111111111");

        // Assert: resultado y estado observable
        assertEquals(1L, reserva.getId());                       // pasó por reservaRepository.guardar
        assertEquals(EstadoReserva.CONFIRMADA, reserva.getEstado());
        assertEquals("AUT123", reserva.getCodigoAutorizacion());  // viene del stub de la pasarela
        assertEquals(new BigDecimal("2813.00"), reserva.getMontoTotal());
        assertEquals(HOY, reserva.getFechaReserva());             // viene del reloj fijo
        assertEquals(8, paquete.getCuposDisponibles());           // 10 - 2 pasajeros
        assertEquals(8, cuposPersistidos.get());
    }

    @Test
    @DisplayName("MK02 - Cliente inexistente")
    void clienteInexistente() {
        when(clienteRepository.buscarPorDocumento(TipoDocumento.DNI, "45678912"))
                .thenReturn(Optional.empty());
        assertEquals("Cliente no registrado", assertThrows(ReservaException.class, this::reservarDos).getMessage());
    }

    @Test
    @DisplayName("MK03 - Paquete inexistente")
    void paqueteInexistente() {
        stubCliente();
        when(paqueteRepository.buscarPorCodigo("CUS-01")).thenReturn(Optional.empty());
        assertEquals("Paquete no encontrado: CUS-01", assertThrows(ReservaException.class, this::reservarDos).getMessage());
    }

    @ParameterizedTest(name = "MK04 - Días hasta la salida = {0}")
    @ValueSource(ints = {-1, 0})
    void salidaVencidaOEnElDia(int dias) {
        paquete = new PaqueteTuristico("CUS-01", "Cusco", TipoDestino.NACIONAL,
                HOY.plusDays(dias), 4, new BigDecimal("1450.00"), 10);
        stubClienteYPaquete();
        ReservaException error = assertThrows(ReservaException.class, this::reservarDos);
        assertEquals("El paquete CUS-01 ya no admite reservas", error.getMessage());
        assertEquals(10, paquete.getCuposDisponibles());
    }

    @Test
    @DisplayName("MK05 - Cupos insuficientes")
    void cuposInsuficientes() {
        stubClienteYPaquete();
        var error = assertThrows(ReservaException.class, () ->
                service.reservar(TipoDocumento.DNI, "45678912", "CUS-01", 11, false, TARJETA));
        assertEquals("No hay cupos suficientes en CUS-01", error.getMessage());
        assertEquals(10, paquete.getCuposDisponibles());
    }

    @Test
    @DisplayName("MK06 - Pago rechazado sin descuento de cupos")
    void pagoRechazado() {
        stubPrecio(false);
        when(pasarelaPago.cobrar(TARJETA, MONTO)).thenReturn(ResultadoPago.rechazado("Fondos insuficientes"));
        var error = assertThrows(PagoRechazadoException.class, this::reservarDos);
        assertTrue(error.getMessage().contains("Fondos insuficientes"));
        assertEquals(10, paquete.getCuposDisponibles());
    }

    @Test
    @DisplayName("MK07 - Devuelve la instancia del repositorio y conserva el seguro")
    void devuelveReservaDelRepositorio() {
        stubPrecio(true);
        when(pasarelaPago.cobrar(TARJETA, MONTO)).thenReturn(ResultadoPago.aprobado("AUT123"));
        Reserva guardada = reservaConfirmada(MONTO, true);
        when(reservaRepository.guardar(any(Reserva.class))).thenAnswer(inv -> {
            Reserva recibida = inv.getArgument(0);
            assertAll(() -> assertTrue(recibida.isSeguroCancelacion()),
                    () -> assertEquals(2, recibida.getPasajeros()),
                    () -> assertEquals(HOY, recibida.getFechaReserva()));
            return guardada;
        });
        Reserva devuelta = service.reservar(TipoDocumento.DNI, "45678912", "CUS-01", 2, true, TARJETA);
        assertAll(() -> assertSame(guardada, devuelta),
                () -> assertEquals(42L, devuelta.getId()),
                () -> assertEquals(EstadoReserva.CONFIRMADA, devuelta.getEstado()),
                () -> assertEquals("AUT123", devuelta.getCodigoAutorizacion()),
                () -> assertEquals(MONTO, devuelta.getMontoTotal()),
                () -> assertEquals(HOY, devuelta.getFechaReserva()),
                () -> assertEquals(8, paquete.getCuposDisponibles()));
    }

    @Test
    @DisplayName("MK08 - Fallo del notificador al reservar")
    void reservaAunqueFalleLaNotificacion() {
        stubPrecio(false);
        when(pasarelaPago.cobrar(TARJETA, MONTO)).thenReturn(ResultadoPago.aprobado("AUT123"));
        when(reservaRepository.guardar(any(Reserva.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new IllegalStateException("Notificador fuera de servicio"))
                .when(notificador).enviarConfirmacion(any(Reserva.class));
        Reserva reserva = reservarDos();
        assertAll(() -> assertEquals(EstadoReserva.CONFIRMADA, reserva.getEstado()),
                () -> assertEquals("AUT123", reserva.getCodigoAutorizacion()),
                () -> assertFalse(reserva.isSeguroCancelacion()),
                () -> assertEquals(8, paquete.getCuposDisponibles()));
    }

    @Test
    @DisplayName("MK09 - Reserva inexistente")
    void cancelarIdInexistente() {
        when(reservaRepository.buscarPorId(42L)).thenReturn(Optional.empty());
        assertEquals("Reserva no encontrada: 42",
                assertThrows(ReservaException.class, () -> service.cancelar(42L)).getMessage());
    }

    @ParameterizedTest(name = "MK10 - Estado = {0}")
    @EnumSource(value = EstadoReserva.class, names = {"PENDIENTE", "CANCELADA"})
    void cancelarReservaNoConfirmada(EstadoReserva estado) {
        Reserva reserva = new Reserva(cliente, paquete, 2, false, MONTO, HOY);
        if (estado == EstadoReserva.CANCELADA) {
            reserva.cancelar();
        }
        when(reservaRepository.buscarPorId(42L)).thenReturn(Optional.of(reserva));
        assertAll(() -> assertEquals("Solo se pueden cancelar reservas confirmadas",
                        assertThrows(ReservaException.class, () -> service.cancelar(42L)).getMessage()),
                () -> assertEquals(estado, reserva.getEstado()),
                () -> assertEquals(10, paquete.getCuposDisponibles()));
    }

    @Test
    @DisplayName("MK11 - Reembolso aprobado y redondeo HALF_UP")
    void reembolsoAprobadoRedondeaYLiberarCupos() {
        Reserva reserva = stubCancelacion(new BigDecimal("100.02"), 25);
        AtomicInteger cuposPersistidos = new AtomicInteger(8);
        simularPersistenciaDeCupos(cuposPersistidos);
        BigDecimal esperado = new BigDecimal("25.01");
        when(pasarelaPago.reembolsar("AUT123", esperado)).thenReturn(ResultadoPago.aprobado("R123"));
        comprobarCancelacion(reserva, esperado);
        assertEquals(10, cuposPersistidos.get());
    }

    @Test
    @DisplayName("MK12 - Reembolso rechazado conserva la reserva y los cupos")
    void reembolsoRechazado() {
        Reserva reserva = stubCancelacion(MONTO, 25);
        when(pasarelaPago.reembolsar("AUT123", REEMBOLSO_25)).thenReturn(ResultadoPago.rechazado("Banco fuera de servicio"));
        var error = assertThrows(PagoRechazadoException.class, () -> service.cancelar(42L));
        assertAll(() -> assertTrue(error.getMessage().contains("Banco fuera de servicio")),
                () -> assertEquals(EstadoReserva.CONFIRMADA, reserva.getEstado()),
                () -> assertEquals(8, paquete.getCuposDisponibles()));
    }

    @Test
    @Tag("defecto")
    @DisplayName("MK13 - DEF-03: reembolso cero evita la pasarela")
    void cancelarSinReembolsoAunqueLaPasarelaNoEsteDisponible() {
        Reserva reserva = stubCancelacion(MONTO, 0);
        BigDecimal cero = new BigDecimal("0.00");
        // Una cancelación que cumple RN11 no usa este stub.
        lenient().when(pasarelaPago.reembolsar("AUT123", cero))
                .thenReturn(ResultadoPago.rechazado("Banco fuera de servicio"));
        comprobarCancelacion(reserva, cero);
    }

    @Test
    @DisplayName("MK14 - Fallo del notificador al cancelar")
    void cancelaAunqueFalleLaNotificacion() {
        Reserva reserva = stubCancelacion(MONTO, 25);
        when(pasarelaPago.reembolsar("AUT123", REEMBOLSO_25)).thenReturn(ResultadoPago.aprobado("R123"));
        doThrow(new IllegalStateException("Notificador fuera de servicio"))
                .when(notificador).enviarCancelacion(eq(reserva), eq(REEMBOLSO_25));
        comprobarCancelacion(reserva, REEMBOLSO_25);
    }

    private Reserva reservarDos() {
        return service.reservar(TipoDocumento.DNI, "45678912", "CUS-01", 2, false, TARJETA);
    }

    private void stubCliente() {
        when(clienteRepository.buscarPorDocumento(TipoDocumento.DNI, "45678912")).thenReturn(Optional.of(cliente));
    }

    private void stubClienteYPaquete() {
        stubCliente();
        when(paqueteRepository.buscarPorCodigo("CUS-01")).thenReturn(Optional.of(paquete));
    }

    private void stubPrecio(boolean seguro) {
        stubClienteYPaquete();
        when(calculadoraPrecio.calcular(paquete, 2, CategoriaCliente.FRECUENTE, seguro)).thenReturn(MONTO);
    }

    private Reserva reservaConfirmada(BigDecimal monto, boolean seguro) {
        Reserva reserva = new Reserva(cliente, paquete, 2, seguro, monto, HOY);
        reserva.setId(42L);
        reserva.confirmar("AUT123");
        return reserva;
    }

    private Reserva stubCancelacion(BigDecimal monto, int porcentaje) {
        Reserva reserva = reservaConfirmada(monto, false);
        paquete.reservarCupos(2);
        when(reservaRepository.buscarPorId(42L)).thenReturn(Optional.of(reserva));
        when(politicaCancelacion.porcentajeReembolso(reserva, HOY)).thenReturn(porcentaje);
        return reserva;
    }

    private void comprobarCancelacion(Reserva reserva, BigDecimal esperado) {
        assertAll(() -> assertEquals(esperado, service.cancelar(42L)),
                () -> assertEquals(EstadoReserva.CANCELADA, reserva.getEstado()),
                () -> assertEquals(10, paquete.getCuposDisponibles()));
    }

    private void simularPersistenciaDeCupos(AtomicInteger cuposPersistidos) {
        doAnswer(inv -> {
            PaqueteTuristico guardado = inv.getArgument(0);
            cuposPersistidos.set(guardado.getCuposDisponibles());
            return null;
        }).when(paqueteRepository).guardar(eq(paquete));
    }
}
