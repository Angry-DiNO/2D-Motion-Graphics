package com.angrydino.motiongraphics.editor;

import java.util.ArrayList;
import java.util.List;

/** Snaps a moving box to the canvas edges and center and to other elements; reports guide lines. */
public final class SnapEngine {

    public static final class Result {
        /** Offset to add to the move so the box lands on the snap target. */
        public double dx;
        public double dy;
        /** Guide lines as x1, y1, x2, y2 in project pixels. */
        public final List<double[]> guides = new ArrayList<double[]>();
    }

    private SnapEngine() {
    }

    /**
     * @param box       moving box minX, minY, maxX, maxY
     * @param others    boxes of other elements, same layout
     * @param threshold snap distance in project pixels
     */
    public static Result snap(double[] box, double canvasW, double canvasH, List<double[]> others, double threshold) {
        Result r = new Result();
        double[] xs = {box[0], (box[0] + box[2]) / 2, box[2]};
        double[] ys = {box[1], (box[1] + box[3]) / 2, box[3]};

        List<Double> targetX = new ArrayList<Double>();
        List<Double> targetY = new ArrayList<Double>();
        targetX.add(0.0);
        targetX.add(canvasW / 2);
        targetX.add(canvasW);
        targetY.add(0.0);
        targetY.add(canvasH / 2);
        targetY.add(canvasH);
        for (double[] o : others) {
            targetX.add(o[0]);
            targetX.add((o[0] + o[2]) / 2);
            targetX.add(o[2]);
            targetY.add(o[1]);
            targetY.add((o[1] + o[3]) / 2);
            targetY.add(o[3]);
        }

        double bestX = threshold + 1;
        double snapX = 0;
        double guideX = 0;
        for (double x : xs) {
            for (double t : targetX) {
                double d = t - x;
                if (Math.abs(d) <= threshold && Math.abs(d) < Math.abs(bestX)) {
                    bestX = d;
                    snapX = d;
                    guideX = t;
                }
            }
        }
        double bestY = threshold + 1;
        double snapY = 0;
        double guideY = 0;
        for (double y : ys) {
            for (double t : targetY) {
                double d = t - y;
                if (Math.abs(d) <= threshold && Math.abs(d) < Math.abs(bestY)) {
                    bestY = d;
                    snapY = d;
                    guideY = t;
                }
            }
        }
        if (Math.abs(bestX) <= threshold) {
            r.dx = snapX;
            r.guides.add(new double[]{guideX, 0, guideX, canvasH});
        }
        if (Math.abs(bestY) <= threshold) {
            r.dy = snapY;
            r.guides.add(new double[]{0, guideY, canvasW, guideY});
        }
        return r;
    }
}
