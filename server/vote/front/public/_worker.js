// Gives the vote service a neutral address. Everything happens in ../src.
export default {
  fetch: (request, env) => env.VOTE.fetch(request),
};
