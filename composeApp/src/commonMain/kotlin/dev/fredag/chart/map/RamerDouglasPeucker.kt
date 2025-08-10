package dev.fredag.chart.map

import kotlin.math.pow
import kotlin.math.sqrt
import mil.nga.sf.Point


private fun sqr(x: Double): Double {
    return x.pow(2.0)
}

private fun distanceBetweenPoints(v: Point, w: Point): Double {
    return sqr(v.x - w.x) + sqr(v.y - w.y)
}

private fun distanceToSegmentSquared(
    p: Point,
    v: Point,
    w: Point
): Double {
    val l2 = distanceBetweenPoints(v, w)
    if (l2 == 0.0) return distanceBetweenPoints(p, v)
    val t = ((p.x - v.x) * (w.x - v.x) + (p.y - v.y) * (w.y - v.y)) / l2
    if (t < 0) return distanceBetweenPoints(p, v)
    if (t > 1) return distanceBetweenPoints(p, w)
    val projection = Point(v.x + t * (w.x - v.x), v.y + t * (w.y - v.y))
    return distanceBetweenPoints(p, projection)
}

private fun perpendicularDistance(
    p: Point,
    v: Point,
    w: Point
): Double {
    return sqrt(distanceToSegmentSquared(p, v, w))
}

private fun douglasPeuckerInternal(
    list: MutableList<Point>,
    s: Int,
    e: Int,
    epsilon: Double,
    resultList: MutableList<Point>
) {
    // Find the point with the maximum distance
    var dmax = 0.0
    var index = 0

    val start = s
    val end = e - 1
    for (i in start + 1..<end) {
        val d = perpendicularDistance(list[i], list[start], list[end])
        if (d > dmax) {
            index = i
            dmax = d
        }
    }
    // If max distance is greater than epsilon, recursively simplify
    if (dmax > epsilon) {
        // Recursive call
        douglasPeuckerInternal(list, s, index, epsilon, resultList)
        douglasPeuckerInternal(list, index, e, epsilon, resultList)
    } else {
        if ((end - start) > 0) {
            resultList.add(list[start])
            resultList.add(list[end])
        } else {
            resultList.add(list[start])
        }
    }
}

/**
 * Given a curve composed of line segments find a similar curve with fewer points.
 *
 * @param list List of Double[] points (x,y)
 * @param epsilon Distance dimension
 * @return Similar curve with fewer points
 */
fun douglasPeucker(
    list: MutableList<Point>,
    epsilon: Double
): MutableList<Point> {
    val resultList = mutableListOf<Point>()
    douglasPeuckerInternal(list, 0, list.size, epsilon, resultList)
    return resultList
}