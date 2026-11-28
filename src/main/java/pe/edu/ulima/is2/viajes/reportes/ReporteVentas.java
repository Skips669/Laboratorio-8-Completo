package pe.edu.ulima.is2.viajes.reportes;

import pe.edu.ulima.is2.viajes.modelo.EstadoReserva;
import pe.edu.ulima.is2.viajes.modelo.Reserva;
import pe.edu.ulima.is2.viajes.modelo.TipoDestino;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reporte mensual de ventas de la agencia.
 */
public class ReporteVentas {
    private static final int UMBRAL_COMISION_ALTA = 50000;
    private static final int UMBRAL_COMISION_MEDIA = 20000;
    private static final double TASA_COMISION_ALTA = 0.05;
    private static final double TASA_COMISION_MEDIA = 0.03;
    private static final double TASA_COMISION_BASE = 0.01;

    public String generar(List<Reserva> lista, int mes, int anio) {
        String rep = "REPORTE DE VENTAS " + (mes < 10 ? "0" : "") + mes + "/" + anio + "\n";
        rep += "----------------------------------------\n";

        Resumen nacional = resumir(lista, mes, anio, TipoDestino.NACIONAL);
        Resumen internacional = resumir(lista, mes, anio, TipoDestino.INTERNACIONAL);
        int cn = nacional.reservas(), ci = internacional.reservas();
        int pn = nacional.pasajeros(), pi = internacional.pasajeros();
        double tn = nacional.importe(), ti = internacional.importe();
        rep += "Nacional:      " + cn + " reservas, " + pn + " pasajeros, S/ "
                + String.format(Locale.US, "%.2f", tn) + "\n";
        rep += "Internacional: " + ci + " reservas, " + pi + " pasajeros, S/ "
                + String.format(Locale.US, "%.2f", ti) + "\n";
        rep += "TOTAL:         " + (cn + ci) + " reservas, " + (pn + pi) + " pasajeros, S/ "
                + String.format(Locale.US, "%.2f", tn + ti) + "\n";

        // comision para los vendedores segun el total vendido
        double com;
        if (tn + ti > UMBRAL_COMISION_ALTA) {
            com = (tn + ti) * TASA_COMISION_ALTA;
        } else if (tn + ti > UMBRAL_COMISION_MEDIA) {
            com = (tn + ti) * TASA_COMISION_MEDIA;
        } else {
            com = (tn + ti) * TASA_COMISION_BASE;
        }
        rep += "Comision vendedores: S/ " + String.format(Locale.US, "%.2f", com) + "\n";

        // destino mas vendido (por pasajeros)
        Map<String, Integer> m = new TreeMap<>();
        for (Reserva x : lista) {
            if (correspondeAlPeriodo(x, mes, anio)) {
                String d = x.getPaquete().getDestino();
                if (m.containsKey(d)) {
                    m.put(d, m.get(d) + x.getPasajeros());
                } else {
                    m.put(d, x.getPasajeros());
                }
            }
        }
        String top = "-";
        int max = 0;
        for (String k : m.keySet()) {
            if (m.get(k) > max) {
                max = m.get(k);
                top = k;
            }
        }
        rep += "Destino mas vendido: " + top + (max > 0 ? " (" + max + " pasajeros)" : "") + "\n";
        return rep;
    }

    private record Resumen(double importe, int reservas, int pasajeros) {}

    private static Resumen resumir(List<Reserva> reservas, int mes, int anio, TipoDestino tipo) {
        double importe = 0;
        int cantidad = 0;
        int pasajeros = 0;
        for (Reserva reserva : reservas) {
            if (correspondeAlPeriodo(reserva, mes, anio) && reserva.getPaquete().getTipoDestino() == tipo) {
                importe += reserva.getMontoTotal().doubleValue();
                cantidad++;
                pasajeros += reserva.getPasajeros();
            }
        }
        return new Resumen(importe, cantidad, pasajeros);
    }

    private static boolean correspondeAlPeriodo(Reserva reserva, int mes, int anio) {
        return reserva.getEstado() == EstadoReserva.CONFIRMADA
                && reserva.getFechaReserva().getMonthValue() == mes
                && reserva.getFechaReserva().getYear() == anio;
    }
}
