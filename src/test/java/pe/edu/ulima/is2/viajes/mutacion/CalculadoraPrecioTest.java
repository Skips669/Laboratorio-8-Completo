package pe.edu.ulima.is2.viajes.mutacion;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import pe.edu.ulima.is2.viajes.modelo.CategoriaCliente;
import pe.edu.ulima.is2.viajes.modelo.PaqueteTuristico;
import pe.edu.ulima.is2.viajes.modelo.TipoDestino;
import pe.edu.ulima.is2.viajes.servicio.CalculadoraPrecio;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CalculadoraPrecioTest {
    private final CalculadoraPrecio calculadora = new CalculadoraPrecio();

    private PaqueteTuristico paquete(TipoDestino tipo, int mes, String precio) {
        return new PaqueteTuristico("P-01", "Destino", tipo, LocalDate.of(2027, mes, 10),
                5, new BigDecimal(precio), 30);
    }

    @ParameterizedTest(name = "PM01 - {0} pasajeros fuera de rango")
    @ValueSource(ints = {0, 21})
    void rechazaFueraDelRango(int pasajeros) {
        var destino = paquete(TipoDestino.NACIONAL, 5, "1000.00");
        assertThrows(IllegalArgumentException.class, () ->
                calculadora.calcular(destino, pasajeros, CategoriaCliente.REGULAR, false));
    }

    @ParameterizedTest(name = "PM02 - {0} pasajeros: S/ {1}")
    @CsvSource({"1,1000.00", "3,3000.00", "4,3800.00", "7,6650.00", "8,7200.00", "20,18000.00"})
    void calculaEnLosLimitesDeGrupo(int pasajeros, String total) {
        var destino = paquete(TipoDestino.NACIONAL, 5, "1000.00");
        assertEquals(new BigDecimal(total), calculadora.calcular(destino, pasajeros, CategoriaCliente.REGULAR, false));
    }

    @ParameterizedTest(name = "PM03 - Mes {0}: S/ {1}")
    @CsvSource({"1,1150.00", "2,1150.00", "7,1150.00", "12,1150.00", "5,1000.00"})
    void aplicaRecargoSoloEnLosMesesDeTemporadaAlta(int mes, String total) {
        var destino = paquete(TipoDestino.NACIONAL, mes, "1000.00");
        assertEquals(new BigDecimal(total), calculadora.calcular(destino, 1, CategoriaCliente.REGULAR, false));
    }

    @ParameterizedTest(name = "PM04 - {0} pasajeros {1}, mes {2}, {3}, seguro={4}")
    @CsvSource({
            "1,FRECUENTE,5,NACIONAL,false,970.00",
            "1,VIP,5,NACIONAL,false,930.00",
            "5,FRECUENTE,7,NACIONAL,false,5290.00",
            "8,VIP,5,NACIONAL,false,6800.00",
            "4,FRECUENTE,5,NACIONAL,true,3820.00",
            "10,VIP,12,INTERNACIONAL,true,10375.00"
    })
    void componeRecargoDescuentosYSeguro(int pasajeros, CategoriaCliente categoria, int mes,
                                       TipoDestino tipo, boolean seguro, String total) {
        var destino = paquete(tipo, mes, "1000.00");
        assertEquals(new BigDecimal(total), calculadora.calcular(destino, pasajeros, categoria, seguro));
    }

    @Test
    @DisplayName("PM05 - Redondea 9.765 a 9.77, con escala de dos decimales")
    void redondeaMitadHaciaArriba() {
        var destino = paquete(TipoDestino.NACIONAL, 5, "10.50");
        assertEquals(new BigDecimal("9.77"), calculadora.calcular(destino, 1, CategoriaCliente.VIP, false));
    }
}
