void x() {
    a: for (int i = 0;
            i < 9;
            i++) {
        continue a;
    }
}
/* expected:
1    START  -> 2
2    FOR_IN -> 2
2    CHOICE -> end or 5 (cond: 3:13)
5    CONTIN -> 4
4    FOR_UP -> 2
*/