package pe.edu.ulima.is2.viajes.reportes;

import pe.edu.ulima.is2.viajes.modelo.CategoriaCliente;
import pe.edu.ulima.is2.viajes.modelo.EstadoReserva;
import pe.edu.ulima.is2.viajes.modelo.Reserva;
import pe.edu.ulima.is2.viajes.modelo.TipoDestino;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Genera el texto del comprobante de pago (boleta o factura) de una reserva.
 */
public class GeneradorComprobante {
    private static final double UMBRAL_DOCUMENTO_BOLETA = 700;
    private static final double FACTOR_IGV = 1.18;

    private int correlativoBoleta = 1;  // correlativo de boletas
    private int correlativoFactura = 1; // correlativo de facturas

    // Genera el comprobante
    public String generar(Reserva reserva, String tipo, String ruc, String razonSocial, String direccion,
                          boolean detalle, LocalDate fecha) {
        return generar(reserva, tipo, new DatosFactura(ruc, razonSocial, direccion), detalle, fecha);
    }

    private String generar(Reserva reserva, String tipo, DatosFactura datos, boolean detalle, LocalDate fecha) {
        String comprobante = "";
        // obtener el total
        double montoTotal = reserva.getMontoTotal().doubleValue();
        if (reserva.getEstado() == EstadoReserva.CANCELADA) {
            throw new IllegalStateException("No se emite comprobante de una reserva cancelada");
        }
        if (tipo.equals("BOLETA")) {
            comprobante += cabecera();
            comprobante += "BOLETA DE VENTA ELECTRONICA B001-" + String.format("%06d", correlativoBoleta) + "\n";
            correlativoBoleta++;
            comprobante += "Fecha de emision: " + formatearFecha(fecha) + "\n";
            comprobante += "Cliente: " + reserva.getCliente().getNombres() + "\n";
            // si el monto supera 700 se debe mostrar el documento del cliente
            if (montoTotal > UMBRAL_DOCUMENTO_BOLETA) {
                comprobante += "Documento: " + reserva.getCliente().getTipoDocumento() + " "
                        + reserva.getCliente().getNumeroDocumento() + "\n";
            }
            comprobante += "----------------------------------------\n";
            if (detalle) {
                comprobante += detallePaquete(reserva);
            }
        } else if (tipo.equals("FACTURA")) {
            // validar datos.ruc()
            if (datos.ruc() == null || datos.ruc().length() != 11 || !(datos.ruc().startsWith("10") || datos.ruc().startsWith("20"))) {
                throw new IllegalArgumentException("RUC invalido");
            }
            if (datos.razonSocial() == null || datos.razonSocial().trim().isEmpty()) {
                throw new IllegalArgumentException("La razon social es obligatoria");
            }
            comprobante += cabecera();
            comprobante += "FACTURA ELECTRONICA F001-" + String.format("%06d", correlativoFactura) + "\n";
            correlativoFactura++;
            comprobante += "Fecha de emision: " + formatearFecha(fecha) + "\n";
            comprobante += "Senor(es): " + datos.razonSocial().trim() + "\n";
            comprobante += "RUC: " + datos.ruc() + "\n";
            if (datos.direccion() != null && !datos.direccion().trim().isEmpty()) {
                comprobante += "Direccion: " + datos.direccion().trim() + "\n";
            }
            comprobante += "----------------------------------------\n";
            if (detalle) {
                comprobante += detallePaquete(reserva);
            }
            // los paquetes internacionales son exportacion de servicios y no pagan IGV
            if (reserva.getPaquete().getTipoDestino() == TipoDestino.INTERNACIONAL) {
                comprobante += "OP. EXONERADA: S/ " + String.format(Locale.US, "%.2f", montoTotal) + "\n";
                comprobante += "IGV (18%): S/ " + String.format(Locale.US, "%.2f", 0.0) + "\n";
            } else {
                double baseGravada = montoTotal / FACTOR_IGV;
                double impuesto = montoTotal - baseGravada;
                comprobante += "OP. GRAVADA: S/ " + String.format(Locale.US, "%.2f", baseGravada) + "\n";
                comprobante += "IGV (18%): S/ " + String.format(Locale.US, "%.2f", impuesto) + "\n";
            }
        } else {
            throw new IllegalArgumentException("Tipo de comprobante desconocido: " + tipo);
        }
        comprobante += "TOTAL: S/ " + String.format(Locale.US, "%.2f", montoTotal) + "\n";
        // pie
        comprobante += "========================================\n";
        if (reserva.getCliente().getCategoria() == CategoriaCliente.VIP) {
            comprobante += "Gracias por ser cliente VIP!\n";
        } else if (reserva.getCliente().getCategoria() == CategoriaCliente.FRECUENTE) {
            comprobante += "Gracias por viajar nuevamente con nosotros\n";
        } else {
            comprobante += "Gracias por su preferencia\n";
        }
        return comprobante;
    }


    private static String cabecera() {
        return "========================================\n"
                + "       AGENCIA DE VIAJES ULIMA TOURS\n"
                + "            RUC 20123456789\n"
                + "========================================\n";
    }

    private static String formatearFecha(LocalDate fecha) {
        return (fecha.getDayOfMonth() < 10 ? "0" : "") + fecha.getDayOfMonth() + "/"
                + (fecha.getMonthValue() < 10 ? "0" : "") + fecha.getMonthValue() + "/" + fecha.getYear();
    }

    private static String detallePaquete(Reserva reserva) {
        var paquete = reserva.getPaquete();
        String detalle = "Paquete: " + paquete.getCodigo() + " - " + paquete.getDestino() + "\n"
                + "Salida: " + formatearFecha(paquete.getFechaSalida()) + " (" + paquete.getDuracionDias() + " dias)\n"
                + "Pasajeros: " + reserva.getPasajeros() + " x S/ "
                + String.format(Locale.US, "%.2f", paquete.getPrecioPorPersona().doubleValue()) + "\n";
        if (reserva.isSeguroCancelacion()) {
            detalle += "Incluye seguro de cancelacion\n";
        }
        return detalle + "----------------------------------------\n";
    }

    private record DatosFactura(String ruc, String razonSocial, String direccion) {}
}
