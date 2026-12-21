void x() {
    a: b: do {
        while (true) {
            if (a == 1)
                continue a;
            continue b;
        }
    } while (a < 9);
}
/* expected:
1    START  -> 3
3    CHOICE -> 2 or 4 (cond: 3:16)
2    CHOICE -> end or 3 (cond: 8:14)
4    CHOICE -> 6 or 5 (cond: 4:17)
6    CONTIN -> 2
5    CONTIN -> 2
*/