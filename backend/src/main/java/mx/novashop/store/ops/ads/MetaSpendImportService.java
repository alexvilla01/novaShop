package mx.novashop.store.ops.ads;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mx.novashop.store.ops.shared.ArchivoImportado;
import mx.novashop.store.ops.shared.CsvReader;
import mx.novashop.store.ops.shared.ImportacionEntity;
import mx.novashop.store.ops.shared.ImportacionRepository;
import mx.novashop.store.ops.shared.ResumenImportacion;
import mx.novashop.store.ops.shared.ResumenImportacion.Problema;
import mx.novashop.store.ops.shared.Textos;
import mx.novashop.store.ops.shared.TipoImportacion;
import mx.novashop.store.ops.shared.ValoresCsv;
import mx.novashop.store.shared.InvalidRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importa el informe de Ads Manager con desglose diario por anuncio (FR-015, FR-016, research R-007).
 * Upsert por (fecha, anuncio): reimportar un rango reemplaza el gasto, no lo suma.
 */
@Service
public class MetaSpendImportService {

    private static final List<String> FECHA = List.of("dia", "day", "fecha", "date", "inicio del informe",
        "reporting starts");
    private static final List<String> ANUNCIO_ID = List.of("identificador del anuncio", "id del anuncio", "ad id");
    private static final List<String> ANUNCIO_NOMBRE = List.of("nombre del anuncio", "ad name");
    private static final List<String> CAMPANA_ID = List.of("identificador de la campana", "id de la campana",
        "campaign id");
    private static final List<String> CAMPANA_NOMBRE = List.of("nombre de la campana", "campaign name");
    private static final List<String> CONJUNTO_ID = List.of("identificador del conjunto de anuncios",
        "id del conjunto de anuncios", "ad set id");
    private static final List<String> IMPRESIONES = List.of("impresiones", "impressions");
    private static final List<String> CLICS = List.of("clics en el enlace", "link clicks");
    private static final List<String> MONEDA = List.of("moneda", "currency");
    private static final List<String> GASTO_PREFIJOS = List.of("importe gastado", "amount spent");
    private static final Pattern MONEDA_EN_ENCABEZADO = Pattern.compile("\\(([a-z]{3})\\)");

    private final AnuncioMetaRepository anuncios;
    private final GastoDiarioRepository gastos;
    private final ImportacionRepository importaciones;
    private final Clock clock;

    public MetaSpendImportService(
        AnuncioMetaRepository anuncios,
        GastoDiarioRepository gastos,
        ImportacionRepository importaciones,
        Clock clock
    ) {
        this.anuncios = anuncios;
        this.gastos = gastos;
        this.importaciones = importaciones;
        this.clock = clock;
    }

    private record Columnas(String fecha, String anuncioId, String anuncioNombre, String campanaId,
                            String campanaNombre, String conjuntoId, String gasto, String impresiones,
                            String clics, String moneda) {
    }

    private record Gasto(int fila, LocalDate fecha, String anuncioId, String anuncioNombre, String campanaId,
                         String campanaNombre, String conjuntoId, long gastoCop, Long impresiones, Long clics) {
    }

    @Transactional
    public ResumenImportacion importar(String nombreArchivo, byte[] contenido, String usuario) {
        ArchivoImportado archivo = ArchivoImportado.de(nombreArchivo, contenido);
        CsvReader.Resultado csv = CsvReader.leer(archivo.texto());
        Columnas col = columnas(csv.encabezados());
        OffsetDateTime ahora = OffsetDateTime.now(clock);

        List<Problema> problemas = new ArrayList<>();
        Map<String, Gasto> porClave = new LinkedHashMap<>();
        int errores = 0;
        for (CsvReader.Fila f : csv.filas()) {
            String anuncioId = Textos.limpio(f.get(col.anuncioId()), 40);
            if (anuncioId == null) {
                errores++;
                problemas.add(new Problema(f.numero(), "—", "Fila sin identificador de anuncio (se omite)"));
                continue;
            }
            if (col.moneda() != null && !f.get(col.moneda()).isBlank()
                && !f.get(col.moneda()).equalsIgnoreCase("COP")) {
                throw new InvalidRequestException("El informe está en " + f.get(col.moneda()).toUpperCase(Locale.ROOT)
                    + ". Solo se aceptan importes en pesos colombianos (COP): cambia la moneda de la cuenta o del informe.");
            }
            LocalDate fecha;
            long gasto;
            Long impresiones;
            Long clics;
            try {
                fecha = ValoresCsv.fecha(f.get(col.fecha())).orElse(null);
            } catch (DateTimeException | NumberFormatException ex) {
                fecha = null;
            }
            if (fecha == null) {
                errores++;
                problemas.add(new Problema(f.numero(), anuncioId, "Fecha vacía o no reconocida"));
                continue;
            }
            try {
                gasto = ValoresCsv.pesos(f.get(col.gasto())).orElse(0L);
                impresiones = col.impresiones() == null ? null : ValoresCsv.entero(f.get(col.impresiones())).orElse(null);
                clics = col.clics() == null ? null : ValoresCsv.entero(f.get(col.clics())).orElse(null);
            } catch (NumberFormatException | ArithmeticException ex) {
                errores++;
                problemas.add(new Problema(f.numero(), anuncioId, "Importe, impresiones o clics no numéricos"));
                continue;
            }
            if (gasto < 0) {
                errores++;
                problemas.add(new Problema(f.numero(), anuncioId, "Importe negativo"));
                continue;
            }
            porClave.put(fecha + "|" + anuncioId, new Gasto(f.numero(), fecha, anuncioId,
                Textos.limpio(f.get(col.anuncioNombre()), 255),
                Textos.limpio(f.get(col.campanaId()), 40),
                Textos.limpio(f.get(col.campanaNombre()), 255),
                Textos.limpio(f.get(col.conjuntoId()), 40),
                gasto, impresiones, clics));
        }

        ImportacionEntity registro = importaciones.save(new ImportacionEntity(TipoImportacion.META, archivo.nombre(),
            archivo.sha256(), usuario, ahora));
        Map<String, AnuncioMetaEntity> vistos = new LinkedHashMap<>();
        for (Gasto g : porClave.values()) {
            AnuncioMetaEntity anuncio = vistos.computeIfAbsent(g.anuncioId(),
                id -> anuncios.findById(id).orElseGet(() -> new AnuncioMetaEntity(id)));
            anuncio.actualizar(g.anuncioNombre(), g.conjuntoId(), g.campanaId(), g.campanaNombre(), ahora);
        }
        anuncios.saveAll(vistos.values());
        anuncios.flush();
        for (Gasto g : porClave.values()) {
            GastoDiarioEntity fila = gastos.findByFechaAndAnuncioId(g.fecha(), g.anuncioId())
                .orElseGet(() -> new GastoDiarioEntity(g.fecha(), g.anuncioId()));
            fila.reemplazar(g.gastoCop(), g.impresiones(), g.clics(), registro.getId());
            gastos.save(fila);
        }

        int total = csv.filas().size();
        int ok = total - errores;
        registro.resumen(total, ok, 0, errores, ResumenImportacion.detalle(problemas));
        return new ResumenImportacion(registro.getId(), TipoImportacion.META, total, ok, 0, errores,
            problemas.stream().limit(ResumenImportacion.MAX_PROBLEMAS).toList());
    }

    private static Columnas columnas(List<String> encabezados) {
        String gasto = null;
        for (String e : encabezados) {
            if (GASTO_PREFIJOS.stream().anyMatch(e::startsWith)) {
                gasto = e;
                break;
            }
        }
        String fecha = primero(encabezados, FECHA);
        String anuncioId = primero(encabezados, ANUNCIO_ID);
        if (gasto == null || fecha == null || anuncioId == null) {
            throw new InvalidRequestException("No se reconocen las columnas del informe de Meta. Exporta el informe "
                + "a nivel de anuncio con desglose por día e incluye: \"Día\" (Day), \"Identificador del anuncio\" "
                + "(Ad ID) e \"Importe gastado (COP)\" (Amount spent (COP)).");
        }
        Matcher m = MONEDA_EN_ENCABEZADO.matcher(gasto);
        if (m.find() && !m.group(1).equals("cop")) {
            throw new InvalidRequestException("El importe del informe está en " + m.group(1).toUpperCase(Locale.ROOT)
                + ". Solo se aceptan importes en pesos colombianos (COP): cambia la moneda de la cuenta o del informe.");
        }
        return new Columnas(fecha, anuncioId,
            opcional(primero(encabezados, ANUNCIO_NOMBRE)),
            opcional(primero(encabezados, CAMPANA_ID)),
            opcional(primero(encabezados, CAMPANA_NOMBRE)),
            opcional(primero(encabezados, CONJUNTO_ID)),
            gasto,
            primero(encabezados, IMPRESIONES),
            primero(encabezados, CLICS),
            primero(encabezados, MONEDA));
    }

    private static String primero(List<String> encabezados, List<String> alias) {
        return alias.stream().filter(encabezados::contains).findFirst().orElse(null);
    }

    /** Encabezado que no existe → clave que nunca está en la fila (CsvReader.Fila#get devuelve ""). */
    private static String opcional(String encabezado) {
        return Optional.ofNullable(encabezado).orElse("\u0000sin-columna");
    }
}
