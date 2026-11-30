package consumption.ui;

import consumption.model.ItemConsumption;
import consumption.model.ReglasRuleta.Candidato;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

final class CarruselRuleta extends Pane {
    private static final int PULSOS = 12;
    private final Label[] tarjetas = new Label[3];
    private final Line indicador = new Line();
    private Transition animacion;
    private List<Candidato> candidatos = List.of();
    private int destino;
    private int pasos;
    private double posicion;
    private int centro;
    private AtomicBoolean sonidoActivo;
    private int ultimoPulso;

    CarruselRuleta() {
        setId("ruleta-carrusel");
        setMinHeight(76);
        setPrefHeight(76);
        Rectangle recorte = new Rectangle();
        recorte.widthProperty().bind(widthProperty());
        recorte.heightProperty().bind(heightProperty());
        setClip(recorte);
        for (int i = 0; i < tarjetas.length; i++) {
            Label tarjeta = new Label();
            tarjeta.getStyleClass().add("ruleta-titulo");
            tarjeta.setAlignment(Pos.CENTER);
            tarjeta.setManaged(false);
            tarjetas[i] = tarjeta;
            getChildren().add(tarjeta);
        }
        indicador.getStyleClass().add("ruleta-indicador");
        indicador.setManaged(false);
        getChildren().add(indicador);
        setVisible(false);
        setManaged(false);
    }

    void iniciar(List<Candidato> lista, ItemConsumption elegido, Runnable alTerminar) {
        detener();
        candidatos = lista;
        destino = 0;
        while (candidatos.get(destino).item() != elegido) destino++;
        pasos = lista.size() == 1 ? 0 : PULSOS;
        sonidoActivo = new AtomicBoolean(true);
        ultimoPulso = -1;
        centro = Integer.MIN_VALUE;
        setManaged(true);
        setVisible(true);
        dibujar(0);
        animacion = new Transition() {
            {
                setCycleDuration(Duration.millis(2480));
                setInterpolator(new Interpolator() {
                    @Override
                    protected double curve(double t) {
                        return t * (2 - t);
                    }
                });
            }

            @Override
            protected void interpolate(double fraccion) {
                dibujar(fraccion * pasos);
                int pulso = (int) Math.floor(fraccion * PULSOS + 0.5);
                if (pulso > ultimoPulso) {
                    ultimoPulso = pulso;
                    Sonidos.ruleta(sonidoActivo::get);
                }
            }
        };
        animacion.setOnFinished(e -> {
            detener();
            alTerminar.run();
        });
        animacion.playFromStart();
    }

    private void dibujar(double avance) {
        posicion = avance;
        int nuevoCentro = (int) Math.floor(avance + 0.5);
        if (nuevoCentro != centro) {
            centro = nuevoCentro;
            for (int i = 0; i < tarjetas.length; i++) {
                int indice = Math.floorMod(destino - pasos + centro + i - 1, candidatos.size());
                tarjetas[i].setText(candidatos.get(indice).item().getTitulo());
                tarjetas[i].setVisible(candidatos.size() > 1 || i == 1);
            }
        }
        layoutChildren();
    }

    @Override
    protected void layoutChildren() {
        double ancho = getWidth() * 0.78;
        double medio = getWidth() / 2;
        double desplazamiento = posicion - centro;
        for (int i = 0; i < tarjetas.length; i++) {
            double x = medio - ancho / 2 + (i - 1 - desplazamiento) * ancho;
            tarjetas[i].resizeRelocate(x, 0, ancho, getHeight() - 12);
        }
        indicador.setStartX(medio);
        indicador.setEndX(medio);
        indicador.setStartY(getHeight() - 10);
        indicador.setEndY(getHeight());
    }

    void detener() {
        if (sonidoActivo != null) {
            sonidoActivo.set(false);
            sonidoActivo = null;
        }
        if (animacion != null) {
            animacion.setOnFinished(null);
            animacion.stop();
            animacion = null;
        }
        candidatos = List.of();
        for (Label tarjeta : tarjetas) tarjeta.setText("");
        setVisible(false);
        setManaged(false);
    }
}