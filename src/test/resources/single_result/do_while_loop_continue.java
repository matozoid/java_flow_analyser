void x() {
    do {
        if (a == 1)
            continue;
        a = 2;
    } while (a < 9);
}
/* expected:
1    START  -> 3
3    CHOICE -> 5 or 4 (cond: 3:13)
5    STEP   -> 2
4    CONTIN -> 2
2    CHOICE -> end or 3 (cond: 6:14)
*/