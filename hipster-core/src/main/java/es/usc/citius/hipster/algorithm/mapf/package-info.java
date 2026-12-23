/*
 * Copyright 2014 CITIUS <http://citius.usc.es>, University of Santiago de Compostela.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

/**
 * Multi-agent path finding (MAPF): several agents move at the same time, one step (or a wait) per time step,
 * and must reach their goals without being in the same state at the same time or swapping states. See
 * {@link es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch} and
 * {@link es.usc.citius.hipster.algorithm.mapf.JointProblem}.
 */
package es.usc.citius.hipster.algorithm.mapf;
