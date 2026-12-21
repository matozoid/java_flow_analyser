package com.laamella.javacfa;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.nodeTypes.NodeWithStatements;
import com.github.javaparser.ast.stmt.*;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.UnionType;
import com.github.javaparser.resolution.types.ResolvedType;
import io.vavr.Tuple;
import io.vavr.Tuple2;
import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Option;

import java.util.function.UnaryOperator;

import static com.laamella.javacfa.Flow.Type.*;

public class ControlFlowAnalyser {
    /**
     * @return a list of all possible flows in this compilation unit.
     */
    public CompilationUnitFlows analyse(CompilationUnit compilationUnit) {
        return new CompilationUnitFlows(
                compilationUnit.findAll(ConstructorDeclaration.class).stream()
                        .map(this::analyse)
                        .collect(List.collector()),
                compilationUnit.findAll(MethodDeclaration.class).stream()
                        .map(this::analyse)
                        .collect(List.collector()));
    }

    /**
     * Analyse the control flow in a piece of code.
     *
     * @param node the node to analyse, probably a {@link MethodDeclaration}.
     * @return the control flow graph start node.
     */
    public Flow analyse(Node node) {
        Flow startNode = new Flow(node, START, null);
        Flow flow = analyse(node, null, HashMap.empty(), null, null, HashMap.empty(), null, List.empty());
        if (flow == null) {
            return null;
        }
        startNode.setNext(flow);
        return startNode;
    }

    /**
     * Registers the target for "continue label" for all labels that are directly on this loop.
     */
    private Map<String, Flow> addLabelsOf(Node loop, Map<String, Flow> continueLabels, Flow continueFlow) {
        Node parent = loop.getParentNode().orElse(null);
        while (parent instanceof LabeledStmt) {
            continueLabels = continueLabels.put(((LabeledStmt) parent).getLabel().asString(), continueFlow);
            parent = parent.getParentNode().orElse(null);
        }
        return continueLabels;
    }

    /**
     * @param catchClausesByCatchType the flows that handle exceptions, innermost first.
     *                                An entry without a type handles every exception:
     *                                it is a finally block that runs before the exception leaves the method.
     */
    private Flow analyse(
            Node node,
            Flow back,
            Map<String, Flow> continueLabels,
            Flow next,
            Flow breakTo,
            Map<String, Flow> breakLabels,
            Flow returnFlow,
            List<Tuple2<Option<Type>, Flow>> catchClausesByCatchType) {
        if (node instanceof MethodDeclaration) {
            return ((MethodDeclaration) node).getBody()
                    .map(body -> analyse(body, back, continueLabels, next, next, breakLabels, returnFlow, catchClausesByCatchType))
                    .orElse(null);
        } else if (node instanceof ConstructorDeclaration) {
            return analyse(((ConstructorDeclaration) node).getBody(), back, continueLabels, next, next, breakLabels, returnFlow, catchClausesByCatchType);
        } else if (node instanceof NodeWithStatements) {
            return List.ofAll(((NodeWithStatements<?>) node).getStatements())
                    .foldRight(next, (currentStmt, nextFlow) -> analyse(currentStmt, back, continueLabels, nextFlow, breakTo, breakLabels, returnFlow, catchClausesByCatchType));
        } else if (node instanceof SwitchStmt) {
            return analyseSwitchStmt((SwitchStmt) node, back, continueLabels, next, breakLabels, returnFlow, catchClausesByCatchType);
        } else if (node instanceof EmptyStmt) {
            return next;
        } else if (node instanceof ContinueStmt) {
            return ((ContinueStmt) node).getLabel()
                    .map(SimpleName::asString)
                    .map(label -> continueLabels.get(label)
                            .map(labeledFlow -> new Flow(node, CONTINUE, labeledFlow))
                            .getOrElse(new Flow(node, CONTINUE, null).addError("Continue label not found: " + label)))
                    .orElseGet(() -> new Flow(node, CONTINUE, back));
        } else if (node instanceof BreakStmt) {
            return ((BreakStmt) node).getLabel()
                    .map(SimpleName::asString)
                    .map(label -> breakLabels.get(label)
                            .map(labeledFlow -> new Flow(node, BREAK, labeledFlow))
                            .getOrElse(new Flow(node, BREAK, null).addError("Break label not found: " + label)))
                    .orElseGet(() -> new Flow(node, BREAK, breakTo));
        } else if (node instanceof IfStmt) {
            IfStmt ifStmt = (IfStmt) node;
            Flow ifFlow = new Flow(node, CHOICE, null)
                    .setMayBranchTo(analyse(ifStmt.getThenStmt(), back, continueLabels, next, breakTo, breakLabels, returnFlow, catchClausesByCatchType))
                    .setCondition(ifStmt.getCondition());

            return Option.ofOptional(ifStmt.getElseStmt())
                    .map(elseStmt -> ifFlow.setNext(analyse(elseStmt, back, continueLabels, next, breakTo, breakLabels, returnFlow, catchClausesByCatchType)))
                    .getOrElse(() -> ifFlow.setNext(next));
        } else if (node instanceof ForStmt) {
            ForStmt forStmt = (ForStmt) node;
            Flow forConditionFlow = new Flow(forStmt, CHOICE, next);
            Flow updateFlow = List.ofAll(forStmt.getUpdate())
                    .foldRight(forConditionFlow, (currentUpdater, nextFlow) -> new Flow(currentUpdater, FOR_UPDATE, nextFlow));
            forConditionFlow
                    .setMayBranchTo(analyse(forStmt.getBody(), updateFlow, addLabelsOf(node, continueLabels, updateFlow), updateFlow, next, breakLabels, returnFlow, catchClausesByCatchType))
                    .setCondition(forStmt.getCompare().orElse(null));
            return List.ofAll(forStmt.getInitialization())
                    .foldRight(forConditionFlow, (currentInitializer, nextFlow) -> new Flow(currentInitializer, FOR_INITIALIZATION, nextFlow));
        } else if (node instanceof ForEachStmt) {
            ForEachStmt forEachStmt = (ForEachStmt) node;
            Flow forEachFlow = new Flow(node, CHOICE, next);
            return forEachFlow
                    .setMayBranchTo(analyse(forEachStmt.getBody(), forEachFlow, addLabelsOf(node, continueLabels, forEachFlow), forEachFlow, next, breakLabels, returnFlow, catchClausesByCatchType));
        } else if (node instanceof WhileStmt) {
            WhileStmt whileStmt = (WhileStmt) node;
            Flow whileFlow = new Flow(node, CHOICE, next);
            return whileFlow
                    .setMayBranchTo(analyse(whileStmt.getBody(), whileFlow, addLabelsOf(node, continueLabels, whileFlow), whileFlow, next, breakLabels, returnFlow, catchClausesByCatchType))
                    .setCondition(whileStmt.getCondition());
        } else if (node instanceof DoStmt) {
            DoStmt doStmt = (DoStmt) node;
            Flow conditionFlow = new Flow(node, CHOICE, next);
            Flow bodyFlow = analyse(doStmt.getBody(), conditionFlow, addLabelsOf(node, continueLabels, conditionFlow), conditionFlow, next, breakLabels, returnFlow, catchClausesByCatchType);
            conditionFlow
                    .setMayBranchTo(bodyFlow)
                    .setCondition(doStmt.getCondition());
            return bodyFlow;
        } else if (node instanceof LabeledStmt) {
            LabeledStmt labeledStmt = (LabeledStmt) node;
            String label = labeledStmt.getLabel().asString();
            // Only loops can be continued, so they register the label for "continue" themselves.
            return analyse(labeledStmt.getStatement(), back, continueLabels, next, breakTo, breakLabels.put(label, next), returnFlow, catchClausesByCatchType);
        } else if (node instanceof SynchronizedStmt) {
            return new Flow(node, STEP, analyse(((SynchronizedStmt) node).getBody(), back, continueLabels, next, breakTo, breakLabels, returnFlow, catchClausesByCatchType));
        } else if (node instanceof TryStmt) {
            return analyseTryStmt((TryStmt) node, back, continueLabels, next, breakTo, breakLabels, returnFlow, catchClausesByCatchType);
        } else if (node instanceof ThrowStmt) {
            try {
                ResolvedType thrownType = ((ThrowStmt) node).getExpression().calculateResolvedType();
                Flow correspondingCatch = catchClausesByCatchType
                        .find(tuple -> tuple._1.map(type -> type.resolve().isAssignableBy(thrownType)).getOrElse(true))
                        .map(tuple -> tuple._2)
                        .getOrElse((Flow) null);
                return new Flow(node, THROW, correspondingCatch);
            } catch (IllegalStateException e) {
                return new Flow(node, THROW, null)
                        .addError("Cannot define a throws-flow without the symbol solver.");
            }
        } else if (node instanceof ReturnStmt) {
            return new Flow(node, RETURN, returnFlow);
        } else if (node instanceof Statement) {
            return new Flow(node, STEP, next);
        }
        // No flow information in whatever we have now.
        return next;
    }

    private Flow analyseTryStmt(TryStmt tryStmt, Flow back, Map<String, Flow> continueLabels, Flow next, Flow breakTo, Map<String, Flow> breakLabels, Flow returnFlow, List<Tuple2<Option<Type>, Flow>> catchClausesByCatchType) {
        // Every flow escaping this statement has to pass through its own copy of the finally block,
        // since each copy continues to a different place.
        UnaryOperator<Flow> throughFinally = target -> tryStmt.getFinallyBlock()
                .map(fb -> analyse(fb, back, continueLabels, target, breakTo, breakLabels, returnFlow, catchClausesByCatchType))
                .orElse(target);
        Flow finallyFlow = throughFinally.apply(next);
        Flow finallyFlowForContinue = throughFinally.apply(back);
        Flow finallyFlowForBreakTo = throughFinally.apply(breakTo);
        Flow finallyFlowForReturn = throughFinally.apply(returnFlow);
        Map<String, Flow> finallyFlowForContinueLabels = continueLabels.mapValues(throughFinally);
        Map<String, Flow> finallyFlowForBreakLabels = breakLabels.mapValues(throughFinally);

        // Exceptions that are not caught here:
        List<Tuple2<Option<Type>, Flow>> escapingExceptions = catchClausesByCatchType.map(cc -> cc.map2(throughFinally));
        if (tryStmt.getFinallyBlock().isPresent() && !catchClausesByCatchType.exists(cc -> cc._1.isEmpty())) {
            escapingExceptions = escapingExceptions.append(Tuple.of(Option.none(), throughFinally.apply(null)));
        }

        List<Tuple2<Option<Type>, Flow>> newCatchClausesByCatchType = escapingExceptions;
        for (CatchClause cc : List.ofAll(tryStmt.getCatchClauses()).reverse()) {
            Flow catchFlow = analyse(cc.getBody(), finallyFlowForContinue, finallyFlowForContinueLabels, finallyFlow, finallyFlowForBreakTo, finallyFlowForBreakLabels, finallyFlowForReturn, escapingExceptions);
            newCatchClausesByCatchType = newCatchClausesByCatchType.prependAll(
                    caughtTypes(cc).map(type -> Tuple.of(Option.of(type), catchFlow)));
        }
        return analyse(tryStmt.getTryBlock(), finallyFlowForContinue, finallyFlowForContinueLabels, finallyFlow, finallyFlowForBreakTo, finallyFlowForBreakLabels, finallyFlowForReturn, newCatchClausesByCatchType);
    }

    private List<Type> caughtTypes(CatchClause catchClause) {
        Type type = catchClause.getParameter().getType();
        if (type instanceof UnionType) {
            return List.<Type>ofAll(((UnionType) type).getElements());
        }
        return List.of(type);
    }

    private Flow analyseSwitchStmt(SwitchStmt switchStmt, Flow back, Map<String, Flow> continueLabels, Flow next, Map<String, Flow> breakLabels, Flow returnFlow, List<Tuple2<Option<Type>, Flow>> catchClausesByCatchType) {
        List<SwitchEntry> entries = List.ofAll(switchStmt.getEntries());

        // Figure out the mapping of entries to statement flows:
        Map<SwitchEntry, Flow> entryToFirstStatementFlow = entries
                .foldRight(Tuple.of(next, HashMap.empty()), (SwitchEntry currentEntry, Tuple2<Flow, Map<SwitchEntry, Flow>> nextEntry) -> {
                    Flow bodyFlow = analyse(currentEntry, back, continueLabels, nextEntry._1, next, breakLabels, returnFlow, catchClausesByCatchType);
                    if (bodyFlow == null) {
                        // Empty entry directly falls through to the next:
                        bodyFlow = nextEntry._1;
                    }
                    return Tuple.of(bodyFlow, nextEntry._2.put(currentEntry, bodyFlow));
                })._2;

        // The default case is taken when no other case matches, no matter where it is positioned.
        Flow noMatchFlow = entries.find(entry -> entry.getLabels().isEmpty())
                .flatMap(entryToFirstStatementFlow::get)
                .getOrElse(next);

        // Create CHOICE nodes pointing to the statement flows and tie them together:
        return entries.foldRight(noMatchFlow, (currentEntry, nextEntry) -> {
            Flow bodyFlow = entryToFirstStatementFlow.get(currentEntry).getOrElseThrow(RuntimeException::new);
            if (currentEntry.getType() != SwitchEntry.Type.STATEMENT_GROUP) {
                bodyFlow.addError("Only classic switch is supported right now.");
            }
            if (currentEntry.getLabels().isEmpty()) {
                // The default case is not a choice. It is where the last choice goes when it doesn't match.
                return nextEntry;
            }

            return new Flow(currentEntry, CHOICE, nextEntry)
                    .setMayBranchTo(bodyFlow)
                    .setCondition(currentEntry.getLabels().get(0));
        });
    }
}
